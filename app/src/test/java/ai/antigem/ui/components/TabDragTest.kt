package ai.antigem.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TabDragTest {
    @Test fun pressNearAnEdgeKeepsItsAnchorButReleaseUsesTheActualSlot() {
        val tabs = TabDrag(4, 400, false, 195f)
        assertEquals(1, tabs.initial)
        assertEquals(1f, tabs.lensAt(195f), .001f)
        assertEquals(1.25f, tabs.lensAt(220f), .001f)
        assertEquals(2, tabs.indexAt(220f))
    }

    @Test fun mirroredDragsHaveTheSameDestinationsAndMotion() {
        val left = TabDrag(5, 500, false, 30f)
        val right = TabDrag(5, 500, true, 470f)
        for (x in listOf(-70f, 0f, 30f, 125f, 200f, 410f, 500f, 580f)) {
            assertEquals(left.indexAt(x), right.indexAt(500f - x))
            assertEquals(left.lensAt(x), right.lensAt(500f - x), .001f)
        }
        assertEquals(0, right.indexAt(600f))
        assertEquals(4, right.indexAt(-20f))
    }
}
