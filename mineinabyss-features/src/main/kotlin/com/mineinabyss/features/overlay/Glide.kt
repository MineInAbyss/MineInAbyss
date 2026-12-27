package com.mineinabyss.features.overlay

import org.bukkit.Bukkit

/**
 * A scroll offset in page heights that the client takes a few ticks to reach
 * @property target Where the displays are sent, [current] is where the client shows them by now
 */
class Glide(private val duration: Int) {
    var target = 0.0
        private set
    private var from = 0.0
    private var end = 0

    val remaining get() = (end - Bukkit.getCurrentTick()).coerceAtLeast(0)
    val current get() = offset(remaining)

    /** [current] a tick from now */
    val next get() = offset((remaining - 1).coerceAtLeast(0))

    private fun offset(remaining: Int) = target + (from - target) * remaining / duration

    fun glideTo(offset: Double) {
        from = current
        target = offset
        end = Bukkit.getCurrentTick() + duration
    }

    fun jumpTo(offset: Double) {
        target = offset
        end = 0
    }
}

/** How long a change of an element takes, it has to end with the glide or the element runs ahead of the others */
internal val Glide?.changeTicks get() = this?.remaining?.takeIf { it > 0 } ?: TRANSFORM_TICKS
