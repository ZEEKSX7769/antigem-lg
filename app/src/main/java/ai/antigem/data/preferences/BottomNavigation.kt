package ai.antigem.data.preferences

internal enum class NavigationStyle { PILLS, BOTTOM, BOTH }
internal enum class NavigationSize { COMPACT, DEFAULT, LARGE }

internal data class BottomNavigation(
    val style: NavigationStyle = NavigationStyle.PILLS,
    val pins: List<String> = defaultPins,
    val overview: List<String> = pages,
    val size: NavigationSize = NavigationSize.DEFAULT,
    val hideWithKeyboard: Boolean = true,
    val haptics: Boolean = true
) {
    val enabled get() = style != NavigationStyle.PILLS
    val showPills get() = style != NavigationStyle.BOTTOM

    // Keep the saved Network slot while the interceptor is off. Fill a short bar
    // temporarily so a feature change never leaves fewer than three destinations.
    fun visiblePins(network: Boolean): List<String> {
        if (network || "network" !in pins) return pins
        val available = pins - "network"
        return (available + defaultPins).distinct().take(maxOf(minPins, available.size))
    }

    fun withVisiblePins(order: List<String>, network: Boolean): BottomNavigation {
        val next = order.toMutableList()
        if (!network && "network" in pins && next.size < maxPins) {
            next.add(pins.indexOf("network").coerceAtMost(next.size), "network")
        }
        return copy(pins = next)
    }

    fun withOverviewOrder(order: List<String>): BottomNavigation {
        val next = order.toMutableList()
        if ("network" !in next) next.add(overview.indexOf("network").coerceIn(0, next.size), "network")
        return copy(overview = next)
    }

    companion object {
        const val minPins = 3
        val pages = listOf("chat", "ide", "terminal", "browser", "notes", "files", "run", "private", "teams", "network")
        val maxPins get() = pages.size
        val defaultPins = listOf("chat", "ide", "terminal", "files")

        fun restore(style: String?, pins: String?, size: String?,
                    hideWithKeyboard: Boolean?, haptics: Boolean?, order: String? = null): BottomNavigation {
            val valid = pins?.split(',')?.filter { it in pages }?.distinct()?.take(maxPins)
            return BottomNavigation(
                style = NavigationStyle.entries.firstOrNull { it.name == style } ?: NavigationStyle.PILLS,
                overview = (order?.split(',').orEmpty().filter { it in pages } + pages).distinct(),
                pins = valid?.takeIf { it.size >= minPins } ?: defaultPins,
                size = NavigationSize.entries.firstOrNull { it.name == size } ?: NavigationSize.DEFAULT,
                hideWithKeyboard = hideWithKeyboard ?: true,
                haptics = haptics ?: true
            )
        }
    }
}
