package ai.antigem.ui.components

/** Freeze slot widths at press time. Logical coordinates run from the first tab
 * toward the last in either layout direction. */
internal class TabDrag(private val count: Int, private val width: Int, private val rtl: Boolean, down: Float) {
    private fun position(x: Float) = (if (rtl) width - x else x) * count / width.coerceAtLeast(1)
    val initial = indexAt(down)
    private val anchor = position(down) - initial

    fun indexAt(x: Float): Int = position(x).toInt().coerceIn(0, count - 1)

    // Keep the grab point under the finger. Ease the lens a little beyond each
    // end of the track without ever selecting an out-of-bounds destination.
    fun lensAt(x: Float) = (position(x) - anchor).coerceIn(-.06f, count - .94f)
}
