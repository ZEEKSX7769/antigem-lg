package ai.antigem.data.context

import android.content.Context
import android.content.SharedPreferences
import ai.antigem.data.local.LocalEnvironmentManager
import ai.antigem.data.local.isAliveCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.regex.Pattern

internal object PromptVariables {
    const val MAX_VARIABLES = 32
    const val MAX_VALUE_LENGTH = 2048
    private const val MAX_OUTPUT_BYTES = 4096
    private const val MAX_INSERTED_CHARS = 8192
    private const val MAX_REPLACEMENTS = 64
    private const val MAX_SCRIPTS_PER_SEND = 3
    private const val MAX_TEMPLATE_CHARS = 32_768
    private const val SCRIPT_BUDGET_MS = 6000L

    private val namePattern = Regex("[a-z][a-z0-9_]{0,31}")
    private val token = Pattern.compile("""\{\{([a-z][a-z0-9_]{0,31})\}\}""")
    private val scriptSlots = Semaphore(2)
    private val builtIns = mapOf<String, (ZonedDateTime) -> String>(
        "sent_date" to { it.format(DateTimeFormatter.ISO_LOCAL_DATE) },
        "sent_time" to { it.format(DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ROOT)) },
        "timezone" to { it.zone.id },
        "lang" to { Locale.getDefault().toLanguageTag() }
    )
    val builtInNames = builtIns.keys.toList()

    fun builtInExamples(): Map<String, String> {
        val now = ZonedDateTime.now()
        return builtIns.mapValues { (_, resolve) -> resolve(now) }
    }

    data class Variable(val name: String, val value: String, val script: Boolean = false)
    data class Config(val enabled: Boolean = false, val variables: Map<String, Variable> = emptyMap()) {
        // First-message context is refreshed when definitions change, independently of their live output.
        val version = if (enabled) "variables:" + variables.hashCode() else ""
    }
    data class Expansion(val values: List<String>, val incomplete: Boolean)

    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val state = MutableStateFlow(Config())
    val config = state.asStateFlow()

    fun init(context: Context, preferences: SharedPreferences) {
        app = context.applicationContext
        prefs = preferences
        val saved = runCatching {
            val json = JSONArray(prefs.getString("prompt_variables", "[]"))
            buildMap {
                for (index in 0 until minOf(json.length(), MAX_VARIABLES)) {
                    val item = json.optJSONObject(index) ?: continue
                    val name = item.optString("name")
                    val value = item.optString("value")
                    if (validName(name) && value.isNotBlank() && value.length <= MAX_VALUE_LENGTH) {
                        put(name, Variable(name, value, item.optBoolean("script")))
                    }
                }
            }
        }.getOrDefault(emptyMap())
        state.value = Config(prefs.getBoolean("prompt_variables_enabled", false), saved)
    }

    fun validName(name: String) = namePattern.matches(name) && name !in builtInNames

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("prompt_variables_enabled", enabled).apply()
        state.value = state.value.copy(enabled = enabled)
    }

    fun save(previous: String?, variable: Variable) {
        val variables = state.value.variables.toMutableMap()
        if (!validName(variable.name) || variable.value.isBlank() || variable.value.length > MAX_VALUE_LENGTH ||
            (previous != variable.name && variable.name in variables) ||
            (previous == null && variables.size >= MAX_VARIABLES)) return
        if (previous != null) variables.remove(previous)
        variables[variable.name] = variable
        store(variables)
    }

    fun delete(name: String) = store(state.value.variables - name)

    private fun store(variables: Map<String, Variable>) {
        val json = JSONArray()
        variables.values.forEach {
            json.put(JSONObject().put("name", it.name).put("value", it.value).put("script", it.script))
        }
        prefs.edit().putString("prompt_variables", json.toString()).apply()
        state.value = state.value.copy(variables = variables)
    }

    fun hasReference(text: String, config: Config): Boolean {
        if (!config.enabled) return false
        val matcher = token.matcher(text).region(0, minOf(text.length, MAX_TEMPLATE_CHARS))
        while (matcher.find()) {
            val name = matcher.group(1)
            if (name in builtInNames || name in config.variables) return true
        }
        return false
    }

    /** A single pass per outgoing block, sharing a clock, result cache and limits for the whole send. */
    suspend fun expand(texts: List<String>, config: Config): Expansion = withContext(Dispatchers.Default) {
        if (!config.enabled) return@withContext Expansion(texts, false)
        val now = ZonedDateTime.now()
        val resolved = HashMap<String, String?>()
        val deadline = android.os.SystemClock.elapsedRealtime() + SCRIPT_BUDGET_MS
        var scripts = 0
        var inserted = 0
        var replacements = 0
        var incomplete = false
        val values = texts.map { text ->
            var from = 0
            val output = StringBuilder()
            val matcher = token.matcher(text).region(0, minOf(text.length, MAX_TEMPLATE_CHARS))
            while (matcher.find()) {
                val name = matcher.group(1) ?: continue
                val source = config.variables[name]
                if (name !in builtInNames && source == null) continue
                if (replacements >= MAX_REPLACEMENTS) {
                    incomplete = true
                    break
                }
                replacements++
                if (name !in resolved) {
                    resolved[name] = when {
                        name in builtIns -> builtIns.getValue(name)(now)
                        source?.script == true -> {
                            val left = deadline - android.os.SystemClock.elapsedRealtime()
                            if (scripts++ < MAX_SCRIPTS_PER_SEND && left > 0 && state.value.enabled) {
                                withTimeoutOrNull(left) { runScript(source.value) }
                            } else null
                        }
                        else -> source?.value
                    }
                }
                val value = resolved[name]?.replace("</antigem-expansion>", "</antigem-expansion\u2060>")
                if (value == null || inserted + value.length > MAX_INSERTED_CHARS) {
                    incomplete = true
                    continue
                }
                output.append(text, from, matcher.start())
                output.append(value)
                from = matcher.end()
                inserted += value.length
            }
            if (from == 0) text else output.append(text, from, text.length).toString()
        }
        Expansion(values, incomplete)
    }

    suspend fun previewScript(path: String): String? = withTimeoutOrNull(SCRIPT_BUDGET_MS) { runScript(path) }

    private suspend fun runScript(path: String): String? = scriptSlots.withPermit {
        withContext(Dispatchers.IO) {
            if (!state.value.enabled) return@withContext null
            try {
                val paths = LocalEnvironmentManager.termuxShellPaths(app)
                val home = File(paths.getValue("HOME")).canonicalFile
                val script = File(home, path).canonicalFile
                val bin = File(paths.getValue("PREFIX"), "bin")
                val bash = File(bin, "bash")
                val timeout = File(bin, "timeout")
                if (File(path).isAbsolute || !script.path.startsWith(home.path + File.separator) ||
                    !script.isFile || !bash.canExecute() || !timeout.canExecute()) return@withContext null
                // GNU timeout supervises the process group. The fixed argv keeps values out of shell syntax.
                val builder = ProcessBuilder(
                    timeout.path, "-k", "1s", "4s",
                    bash.path, "-c", """exec "$0" -- "$1" 2>/dev/null""", bash.path, script.path
                )
                    .directory(script.parentFile)
                builder.environment().apply {
                    clear()
                    putAll(paths)
                    put("PATH", paths.getValue("PATH").removeSuffix(":/system/xbin"))
                    put("LANG", "C.UTF-8")
                }
                val process = builder.start()
                try {
                    process.outputStream.close()
                    val buffer = ByteArray(MAX_OUTPUT_BYTES + 1)
                    val stream = process.inputStream
                    var size = 0
                    // Read only available bytes so a silent script or an inherited pipe cannot block cancellation.
                    while (true) {
                        val available = stream.available()
                        if (available > 0) {
                            val count = stream.read(buffer, size, minOf(available, buffer.size - size))
                            if (count > 0) size += count
                            if (size == buffer.size) return@withContext null
                        } else if (!process.isAliveCompat) {
                            // Check once more after observing exit in case the last write just arrived.
                            if (stream.available() == 0) break
                        } else {
                            delay(25)
                        }
                    }
                    if (process.exitValue() != 0) null
                    else String(buffer, 0, size, Charsets.UTF_8).trim().takeIf { it.isNotEmpty() }
                } finally {
                    if (process.isAliveCompat) process.destroy()
                    runCatching { process.inputStream.close() }
                    runCatching { process.errorStream.close() }
                }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            }
        }
    }
}
