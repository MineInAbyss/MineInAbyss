package com.mineinabyss.features.advancements.menu.ui

import kotlin.math.abs
import kotlin.math.tan

object Screen {
    const val DISTANCE = 4.0

    const val FOV_DEGREES = 70.0
    const val ASPECT = 16.0 / 9.0

    val HALF_HEIGHT = DISTANCE * tan(Math.toRadians(FOV_DEGREES / 2))
    val HALF_WIDTH = HALF_HEIGHT * ASPECT

    const val BLOCKS_PER_PIXEL = 0.025
}

object Layer {
    const val TOOLTIP = 0.01
}

data class Box(val centerX: Double, val bottom: Double, val width: Double, val height: Double) {
    val top get() = bottom + height

    fun contains(x: Double, y: Double) = abs(x - centerX) <= width / 2 && y in bottom..top
}
