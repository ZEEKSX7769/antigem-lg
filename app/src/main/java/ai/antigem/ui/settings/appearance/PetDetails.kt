package ai.antigem.ui.settings.appearance

import ai.antigem.i18n.L
import ai.antigem.ui.components.PetPreview
import ai.antigem.ui.components.PetPreviewController
import ai.antigem.ui.components.pet.PetKind
import ai.antigem.ui.components.pet.PetSettings
import ai.antigem.ui.components.pet.pack.PackInfo
import ai.antigem.ui.components.pet.pack.PackLook
import ai.antigem.ui.components.pet.pack.PetPacks
import ai.antigem.ui.components.rememberFilePickerLauncher
import ai.antigem.ui.settings.*
import ai.antigem.ui.settings.search.SearchableSetting
import ai.antigem.ui.components.pet.pack.PackStates
import ai.antigem.ui.settings.components.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** All reactions share a single simulation. A fresh action supersedes a previous work or mood demo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PetStage(s: PetSettings, kind: PetKind, name: String, info: PackInfo? = null, use: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val look = s.look(kind)
    val selected = s.kind == kind && (info == null || s.packId == info.id)
    var demo by remember { mutableStateOf<(PetPreviewController.() -> Unit)?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var thinking by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(false) }
    val stage = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val active = LocalSettingsReady.current
    val inset = LocalSearchInset.current
    var stageHeight by remember { mutableIntStateOf(0) }
    // A lower action can be tapped while the sample is offscreen and waiting for placement.
    LaunchedEffect(attempt) {
        if (attempt > 0) {
            stage.bringIntoView(androidx.compose.ui.geometry.Rect(0f, -inset(), 1f, stageHeight.toFloat()))
        }
    }

    @Composable
    fun Action(label: String, startsThinking: Boolean = false, play: PetPreviewController.() -> Unit) {
        AssistChip(
            onClick = {
                thinking = startsThinking
                demo = play
                attempt++
            },
            label = { Text(label) }
        )
    }

    SettingsCardRow {
        SettingsGroupLabel(name)
        Box(Modifier.fillMaxWidth().height(172.dp).clip(RoundedCornerShape(SettingsCorner))
            .bringIntoViewRequester(stage).onGloballyPositioned {
                visible = !it.boundsInWindow().isEmpty
                stageHeight = it.size.height
            },
            contentAlignment = Alignment.BottomCenter) {
            SettingsPetSample(kind, look, zoom = 1.45f, packId = info?.id,
                packLook = info?.let { s.packLook(it.id) } ?: PackLook(), workAnim = s.workAnim,
                haptics = false, interactive = false, live = visible && active, attempt = attempt) { controller ->
                demo?.let { play ->
                    play(controller)
                    demo = null
                }
            }
        }
        SearchableSetting(SettingsSection.PET_EDIT, L.settings.alpha.tryAction, keywords = "pet speech mood tap work") {
            PetActionGroup(L.settings.alpha.tryAction) {
                Action(L.pets.settings.tryHi) { wave() }
                Action(L.common.name) { sayName() }
                if (info == null) {
                    Action(L.pets.settings.tryTap) { tap() }
                    Action(kind.specialLabel(look)) { special() }
                    Action(L.pets.settings.trySpin) { spin() }
                } else {
                    Action(L.pets.packs.tapLeft) { tapSide(-1) }
                    Action(L.pets.packs.tapRight) { tapSide(1) }
                    Action(L.pets.packs.tickle) { spin() }
                    Action(info.specialName.ifEmpty { L.pets.packs.special }) { special() }
                }
                Action(L.pets.common.treat) { treat() }
                if (thinking) {
                    Action(L.pets.settings.tryStopThinking) { celebrate() }
                } else {
                    Action(L.pets.settings.tryThink, startsThinking = true) { toggleThinking() }
                }
                Action(L.common.done) { celebrate() }
                Action(L.components.floatingMascot.dance) { dance() }
                Action(L.components.floatingMascot.nap) { nap() }
                Action(L.pets.settings.tryDizzy) { dizzy() }
                Action(L.pets.settings.tryAngry) { angry() }
            }
        }
        if (info != null) {
            SettingsRule()
            SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.tryStates, keywords = "pet pack animation preview") {
                PetActionGroup(L.pets.packs.tryStates) {
                    PackStates.ALL.forEach { state ->
                        Action(stateName(state)) { play(state, 6000L) }
                    }
                }
            }
        }
        SettingsRule()
        if (selected) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(L.pets.settings.isYourPet(name), color = accent)
            }
        } else TextButton(use, Modifier.fillMaxWidth()) { Text(L.pets.settings.useName(name)) }

    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PetActionGroup(title: String, actions: @Composable FlowRowScope.() -> Unit) {
    Column {
        SettingsGroupLabel(title)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            content = actions
        )
    }
}

@Composable
private fun PetName(nick: String, default: String, change: (String) -> Unit) {
    SettingsCardRow {
        SearchableSetting(SettingsSection.PET_EDIT, L.common.name, keywords = "pet nickname") {
            OutlinedTextField(nick, { change(it.take(24)) }, Modifier.fillMaxWidth().padding(16.dp),
                label = { Text(L.common.name) }, singleLine = true, placeholder = { Text(default) },
                supportingText = { Text(L.pets.settings.nicknameHint(default)) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PetEditScreen(kind: PetKind, s: PetSettings, update: PetUpdate) {
    val look = s.look(kind)
    var nick by rememberSaveable(kind) { mutableStateOf(look.nickname) }
    Column(Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(SettingsGap)) {
        PetStage(s, kind, look.name(kind)) { update { it.copy(kind = kind) } }
        PetName(nick, kind.displayName) { value ->
            nick = value
            update { it.withLook(kind, it.look(kind).copy(nickname = value)) }
        }
        SettingsCardRow {
            PetColorsLabel()
            kind.lookNames.forEachIndexed { i, label ->
                if (i > 0) SettingsRule()
                VisualChoice(label, look.palette == i, { update { it.withLook(kind, it.look(kind).copy(palette = i)) } }) {
                    PetPreview(kind, look.copy(palette = i), zoom = .62f, interactive = false, showBubble = false, haptics = false, live = false)
                }
            }
            kind.optionLabel?.let { label ->
                SettingsRule()
                SettingsChoice(label, look.option(kind), kind.optionValues.mapIndexed { i, v -> i to v }) { i ->
                    update { it.withLook(kind, it.look(kind).copy(option = i)) }
                }
            }
            SettingsRule()
            ResetPetLook {
                nick = ""
                update { it.copy(looks = it.looks - kind) }
            }
        }
    }
}

@Composable
private fun PetColorsLabel() {
    SearchableSetting(SettingsSection.PET_EDIT, L.pets.settings.colors, keywords = "pet look style") {
        SettingsGroupLabel(L.pets.settings.colors)
    }
}

@Composable
private fun ResetPetLook(reset: () -> Unit) {
    SearchableSetting(SettingsSection.PET_EDIT, L.pets.settings.resetLook) {
        TextButton(reset, Modifier.fillMaxWidth()) { Text(L.pets.settings.resetLook) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PackEditScreen(packId: String, s: PetSettings, update: PetUpdate, onGone: () -> Unit, store: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val packs by PetPacks.packs.collectAsState()
    val info = packs.firstOrNull { it.id == packId }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val cardColor = settingsCardColor()
    if (info == null) {
        val listed by PetPacks.listed.collectAsState()
        SettingsList { item { SettingsCardRow {
            Text(if (listed) L.pets.packs.missing else L.common.loading, Modifier.padding(16.dp), color = muted)
        } } }
        if (listed && LocalSettingsReady.current) LaunchedEffect(packId) { onGone() }
        return
    }
    val look = s.packLook(packId)
    val name = look.nickname.trim().ifEmpty { info.name }
    var confirmDelete by rememberSaveable(packId) { mutableStateOf(false) }
    var exported by rememberSaveable(packId) { mutableStateOf<String?>(null) }
    val setLook: ((PackLook) -> PackLook) -> Unit = { change ->
        update { it.withPackLook(packId, change(it.packLook(packId))) }
    }
    val saver = rememberFilePickerLauncher(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberFilePickerLauncher
        scope.launch {
            exported = runCatching {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val out = context.contentResolver.openOutputStream(uri) ?: error(L.pets.packs.exportFailed)
                    out.use { PetPacks.exportZip(packId, it) }
                }
                L.pets.packs.exportDone
            }.getOrElse { L.pets.packs.exportFailed }
        }
    }

    var nick by rememberSaveable(packId) { mutableStateOf(look.nickname) }
    Column(Modifier.fillMaxSize().settingsScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(SettingsGap)) {
        PetStage(s, PetKind.PACK, name, info) { update { it.withPack(packId) } }
        PetName(nick, info.name) { value ->
            nick = value
            setLook { it.copy(nickname = value) }
        }
        val target = ai.antigem.ui.settings.search.LocalSettingsSearchNav.current?.target?.row
        var mappings by rememberSaveable(packId) { mutableStateOf(target == "settings.alpha.stateAnimations") }
        SettingsCardRow {
            SearchableSetting(SettingsSection.PET_EDIT, L.settings.alpha.stateAnimations, keywords = "pet pack borrowed own mapping") {
                TargetGrid(mappings, listOf(false to L.settings.alpha.look, true to L.settings.alpha.stateAnimations)) { mappings = it }
            }
        }
        if (mappings) SettingsCardRow {
            PackStates.ALL.forEachIndexed { index, state ->
                if (index > 0) SettingsRule()
                val source = look.stateSources[state]?.takeIf { it in info.states }.orEmpty()
                val default = if (state in info.states) L.pets.packs.own else L.pets.packs.borrowed
                val choices = listOf("" to default) + PackStates.ALL.filter { it != state && it in info.states }.map { it to stateName(it) }
                SettingsChoice(stateName(state), source, choices) { id ->
                    setLook { it.copy(stateSources = if (id.isBlank()) it.stateSources - state else it.stateSources + (state to id)) }
                }
            }
        } else {
            SettingsCardRow {
                PetColorsLabel()
                SettingsChoice(L.settings.alpha.look, look.look, (listOf(L.pets.packs.original) + info.looks).mapIndexed { i, v -> i to v }) { i ->
                    setLook { it.copy(look = i) }
                }
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.hue) {
                        SliderRow(L.pets.packs.hue, look.hue, -180f..180f, 23, { "${it.roundToInt()}°" }) { v -> setLook { it.copy(hue = (v / 15f).roundToInt() * 15f) } }
                    }
                    SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.saturation) {
                        SliderRow(L.pets.packs.saturation, look.sat, 0f..2f, 19, { percent(it) }) { v -> setLook { it.copy(sat = (v * 10f).roundToInt() / 10f) } }
                    }
                    SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.brightness) {
                        SliderRow(L.pets.packs.brightness, look.bright, -0.5f..0.5f, 9, { "${(it * 100).roundToInt()}" }) { v -> setLook { it.copy(bright = (v * 10f).roundToInt() / 10f) } }
                    }
                    ai.antigem.ui.settings.search.searchDependency(!look.customColor, "pets.packs.hue", L.pets.packs.hue) {
                        it == "pets.packs.resetColor"
                    }
                    if (look.customColor) SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.resetColor) {
                        TextButton(onClick = { setLook { it.copy(hue = 0f, sat = 1f, bright = 0f) } }) { Text(L.pets.packs.resetColor) }
                    }
                }
            }

            // ----- motion -----
            Surface(shape = RoundedCornerShape(SettingsCorner), color = cardColor, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    Box(Modifier.padding(horizontal = 14.dp)) {
                        SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.speed) {
                            SliderRow(L.pets.packs.speed, look.speed, 0.25f..3f, 10, { L.pets.settings.multiplier("%.2f".format(it)) }) { v -> setLook { it.copy(speed = (v * 4f).roundToInt() / 4f) } }
                        }
                    }
                    Box(Modifier.padding(horizontal = 14.dp)) {
                        SearchableSetting(SettingsSection.PET_EDIT, L.pets.settings.size) {
                            SliderRow(L.pets.settings.size, look.size, 0.5f..2f, 14, { L.pets.settings.multiplier("%.1f".format(it)) }) { v -> setLook { it.copy(size = (v * 10f).roundToInt() / 10f) } }
                        }
                    }
                    SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.mirror) {
                        SettingsSwitch(L.pets.packs.mirror, look.mirror, { v -> setLook { it.copy(mirror = v) } })
                    }
                }
            }
            SettingsCardRow {
                ResetPetLook {
                    nick = ""
                    update { it.copy(packLooks = it.packLooks - packId) }
                }
            }
        }
        SettingsCardRow {
            SettingsGroupLabel(L.settings.alpha.allPets)
            WorkAnimation(s, update)
        }
        Surface(shape = RoundedCornerShape(SettingsCorner), color = cardColor, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text(info.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                val who = listOfNotNull(info.author.takeIf { it.isNotBlank() }?.let { L.pets.packs.by(it) }, info.license.takeIf { it.isNotBlank() }).joinToString(" · ")
                if (who.isNotEmpty()) Text(who, fontSize = 12.5.sp, color = muted)
                if (info.about.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(info.about, fontSize = 13.sp, lineHeight = 18.sp)
                }
                Spacer(Modifier.height(6.dp))
                Text(L.pets.packs.statsLine(info.animations, info.frames, "%.1f".format(info.bakedBytes / 1048576.0)), fontSize = 12.5.sp, color = muted)
                Text(L.pets.packs.statsLine2(info.cells, if (info.pixelArt) L.pets.packs.pixelArt else L.pets.packs.smoothArt), fontSize = 12.5.sp, color = muted)
                if (info.storeSource.isNotBlank()) Text(info.storeSource, style = MaterialTheme.typography.bodySmall)
                if (info.source.startsWith("https://")) {
                    TextButton(onClick = {
                        runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(info.source)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text(L.pets.packs.source, fontSize = 12.5.sp) }
                }
                if (info.warnings.isNotEmpty()) {
                    var open by rememberSaveable { mutableStateOf(false) }
                    TextButton(onClick = { open = !open }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                        Text(L.pets.packs.notesCount(info.warnings.size), fontSize = 12.5.sp)
                    }
                    if (open) info.warnings.forEach { Text("• $it", fontSize = 12.sp, lineHeight = 16.sp, color = muted) }
                }
            }
        }
        SettingsCardRow {
            SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.export) {
                TextButton({ saver.launch("$packId.zip") }, Modifier.fillMaxWidth()) { Text(L.pets.packs.export) }
            }
            exported?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(16.dp)) }
            SettingsRule()
            SearchableSetting(SettingsSection.PET_EDIT, L.pets.packs.delete) {
                TextButton({ confirmDelete = true }, Modifier.fillMaxWidth()) { Text(L.pets.packs.delete, color = MaterialTheme.colorScheme.error) }
            }
        }
        SettingsRowGroup(listOf(SettingsRowItem(ai.antigem.ui.settings.home.SettingsHomeIcons.Store, ai.antigem.ui.settings.home.homeAccents()[3], L.pets.store.title, onClick = store)))
    }
    if (confirmDelete && LocalSettingsPresented.current) SettingsRemoval(L.pets.packs.deleteConfirm(name), L.pets.packs.deleteSub,
        cancel = { confirmDelete = false }) {
        confirmDelete = false
        scope.launch {
            if (deletePetPack(context, packId)) onGone()
            else exported = L.pets.packs.deleteFailed
        }
    }
}

private fun stateName(st: String): String = when (st) {
    "idle" -> L.pets.packs.stIdle
    "thinking" -> L.pets.packs.stThinking
    "working" -> L.pets.packs.stWorking
    "juggling" -> L.pets.packs.stJuggling
    "sweeping" -> L.pets.packs.stSweeping
    "notification" -> L.pets.packs.stNotification
    "attention" -> L.pets.packs.stAttention
    "error" -> L.pets.packs.stError
    "carrying" -> L.pets.packs.stCarrying
    "sleeping" -> L.pets.packs.stSleeping
    "waking" -> L.pets.packs.stWaking
    else -> st
}

/** A slider that shows its value while dragging and saves once, when let go. */
@Composable
internal fun SliderRow(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    label: (Float) -> String,
    onDone: (Float) -> Unit
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    SettingsSlider(title, draft, range, steps, label, { draft = it }, onFinished = { onDone(draft) })
}
