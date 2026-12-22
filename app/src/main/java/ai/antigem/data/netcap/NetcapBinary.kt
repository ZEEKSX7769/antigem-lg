package ai.antigem.data.netcap

import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** libcap-ng owns bin/netcap. Never launch, overwrite or remove that path, even during migration. */
internal class NetcapBinary(private val binDir: File) {
    private val target = File(binDir, "antigem-netcap")
    private val legacy = File(binDir, "netcap")

    /** Cheap UI hint only. The executable is checked on the IO dispatcher at every engine start. */
    fun hasCandidate(): Boolean = target.canExecute() || (!target.exists() && legacy.canExecute())

    fun ensure(expectedSha256: String, extract: (File) -> Unit): File {
        if (target.canExecute() && target.matchesHash(expectedSha256)) return target

        binDir.mkdirs()
        val tmp = File.createTempFile(".antigem-netcap-", ".tmp", binDir)
        try {
            // A matching engine from an older APK can migrate offline. Recheck the copy before publishing it.
            if (!target.exists() && legacy.matchesHash(expectedSha256)) {
                legacy.inputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
            } else {
                extract(tmp)
            }
            if (!tmp.matchesHash(expectedSha256)) throw IOException("Network Interceptor executable checksum mismatch")
            if (!tmp.setExecutable(true, true) || !tmp.renameTo(target)) throw IOException("Cannot install $target")
            return target
        } finally {
            tmp.delete()
        }
    }

    private fun File.matchesHash(expected: String): Boolean = try {
        if (!isFile || canonicalFile != File(binDir.canonicalFile, name)) false
        else {
            val digest = MessageDigest.getInstance("SHA-256")
            forEachBlock(64 * 1024) { bytes, size -> digest.update(bytes, 0, size) }
            digest.digest().joinToString("") { "%02x".format(it) } == expected
        }
    } catch (_: IOException) {
        false
    }
}
