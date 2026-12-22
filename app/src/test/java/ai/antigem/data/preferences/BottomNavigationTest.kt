package ai.antigem.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomNavigationTest {
    @Test fun existingUsersKeepPillsAndUnknownValuesHaveSafeDefaults() {
        assertEquals(BottomNavigation(), BottomNavigation.restore(null, null, null, null, null))
        val restored = BottomNavigation.restore("old", "chat,chat,unknown", "old", null, null)
        assertEquals(BottomNavigation(), restored)
        assertTrue(restored.showPills)
        assertFalse(restored.enabled)
    }

    @Test fun pinsAndOptionsRestoreIndependentlyFromThePill() {
        val restored = BottomNavigation.restore("BOTTOM", "ide,notes,notes,unknown,files,run,teams,chat",
            "LARGE", false, false)
        assertEquals(listOf("ide", "notes", "files", "run", "teams", "chat"), restored.pins)
        assertEquals(NavigationSize.LARGE, restored.size)
        assertFalse(restored.showPills)
        assertTrue(restored.enabled)
        assertFalse(restored.haptics || restored.hideWithKeyboard)
        val both = restored.copy(style = NavigationStyle.BOTH)
        assertTrue(both.showPills && both.enabled)
    }

    @Test fun aDisabledNetworkPageIsTemporarilyReplacedAndRetainsItsPosition() {
        val original = BottomNavigation(pins = listOf("notes", "network", "ide"))
        assertEquals(listOf("notes", "ide", "chat"), original.visiblePins(false))
        assertEquals(original.pins, original.visiblePins(true))
        val reordered = original.withVisiblePins(listOf("chat", "notes", "ide"), false)
        assertEquals(listOf("chat", "network", "notes", "ide"), reordered.visiblePins(true))
        assertEquals(listOf("chat", "notes", "ide"), reordered.visiblePins(false))
    }

    @Test fun allPagesCanBePinnedAndNetworkReturnsToItsSavedSlot() {
        val pins = BottomNavigation.pages.reversed()
        val saved = BottomNavigation.restore("BOTH", pins.joinToString(","), null, true, true)
        assertEquals(pins, saved.visiblePins(true))
        val offline = saved.visiblePins(false)
        assertEquals(pins - "network", offline)
        val reordered = saved.withVisiblePins(offline.reversed(), network = false)
        assertEquals(listOf("network") + offline.reversed(), reordered.visiblePins(true))
    }

    @Test fun overviewAlwaysHasAllDestinationsAndItsOwnOrder() {
        val config = BottomNavigation.restore("BOTH", null, null, null, null, "run,network,run,unknown,files")
        assertEquals(listOf("run", "network", "files"), config.overview.take(3))
        val moved = config.withOverviewOrder((config.overview - "network").reversed())
        assertEquals(BottomNavigation.pages.toSet(), moved.overview.toSet())
        assertEquals(BottomNavigation.pages.size, moved.overview.size)
        assertEquals("network", moved.overview[1])
        assertEquals(config.pins, moved.pins)
    }
}
