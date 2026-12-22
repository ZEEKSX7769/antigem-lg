package ai.antigem.data.netcap

import java.io.File
import java.io.IOException
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class NetcapBinaryTest {
    @get:Rule val temporary = TemporaryFolder()

    private fun hash(text: String) = MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    @Test fun packageCommandIsNeverUsedOrOverwritten() {
        val bin = temporary.newFolder()
        val other = File(bin, "netcap").apply { writeText("libcap-ng"); setExecutable(true) }
        val binary = NetcapBinary(bin)
        val installed = binary.ensure(hash("engine")) { it.writeText("engine") }
        assertEquals("antigem-netcap", installed.name)
        assertTrue(installed.canExecute())
        assertEquals("libcap-ng", other.readText())
        other.writeText("package upgrade")
        assertEquals(installed, binary.ensure(hash("engine")) { error("unnecessary download") })
    }

    @Test fun matchingLegacyEngineMigratesOffline() {
        val bin = temporary.newFolder()
        val legacy = File(bin, "netcap").apply { writeText("engine"); setExecutable(true) }
        val binary = NetcapBinary(bin)
        assertTrue(binary.hasCandidate())
        val installed = binary.ensure(hash("engine")) { error("unnecessary download") }
        legacy.writeText("another tool")
        assertEquals("engine", installed.readText())
    }

    @Test fun repairsReplacedExecutableAndUpgradesWhenPinChanges() {
        val binary = NetcapBinary(temporary.newFolder())
        val installed = binary.ensure(hash("first")) { it.writeText("first") }
        installed.writeText("wrong")
        assertTrue(installed.canExecute())
        binary.ensure(hash("first")) { it.writeText("first") }
        assertEquals("first", installed.readText())
        binary.ensure(hash("second")) { it.writeText("second") }
        assertEquals("second", installed.readText())
    }

    @Test fun failedUpgradeKeepsPreviousFileAndRemovesTempFile() {
        val bin = temporary.newFolder()
        val binary = NetcapBinary(bin)
        val installed = binary.ensure(hash("old")) { it.writeText("old") }
        val failure = runCatching { binary.ensure(hash("new")) { it.writeText("partial") } }
        assertTrue(failure.exceptionOrNull() is IOException)
        assertEquals("old", installed.readText())
        assertEquals(listOf(installed), bin.listFiles()!!.toList())
    }
}
