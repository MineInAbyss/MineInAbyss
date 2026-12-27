package com.mineinabyss.features.overlay

import org.bukkit.Location
import org.bukkit.util.Vector
import kotlin.math.pow
import kotlin.math.tan

/**
 * Must match the screen's post effect
 * @property scale Share of the screen height the page spans
 */
data class PlaneLayout(val aspect: Double = 2.0, val scale: Double = REFERENCE_SCALE) {
    val pageHeightBlocks = 2 * HALF_HEIGHT * scale
    val pageWidthBlocks = pageHeightBlocks * aspect
    val textZoom = scale / REFERENCE_SCALE
    private val textPixel = TEXT_PIXEL * textZoom

    fun worldAt(eye: Location, x: Double, y: Double, depth: Double = PLANE_DISTANCE): Location {
        val k = depth / PLANE_DISTANCE
        val forward = eye.direction
        val right = Vector(0, 1, 0).crossProduct(forward).normalize().multiply(-1)
        val up = right.clone().crossProduct(forward).normalize()
        return eye.clone()
            .add(forward.clone().multiply(depth))
            .add(right.multiply((x - 0.5) * pageWidthBlocks * k))
            .add(up.multiply((0.5 - y) * pageHeightBlocks * k))
    }

    fun textHeight(pixels: Number, scale: Float) = pixels.toDouble() * textPixel * scale / pageHeightBlocks
    fun textWidth(pixels: Number, scale: Float) = pixels.toDouble() * textPixel * scale / pageWidthBlocks
    /** Pixel row `row` of a glyph sits (2 + ascent - row) px above the display origin */
    fun glyphRow(ascent: Int, row: Number, scale: Float) = textHeight(2 + ascent - row.toDouble(), scale)
    fun widthInPixels(w: Double, scale: Float) = w * pageWidthBlocks / (textPixel * scale)
    fun heightInPixels(h: Double, scale: Float) = h * pageHeightBlocks / (textPixel * scale)

    /** Text wraps at a whole number of pixels, the spare pixel keeps fitted text from wrapping */
    fun scaleToFit(w: Double, pixels: Int, max: Float) = minOf(max, (w * pageWidthBlocks / ((pixels + 1) * textPixel)).toFloat())

    companion object {
        /** Text scales are tuned for a page this share of the screen high, other layouts draw text in proportion so page-unit layouts stay put */
        const val REFERENCE_SCALE = 0.75
        const val PLANE_DISTANCE = 2.0
        const val TEXT_PIXEL = 0.025
        private const val DEFAULT_FOV = 70.0
        private val HALF_HEIGHT = PLANE_DISTANCE * tan(Math.toRadians(DEFAULT_FOV / 2))

        val DEFAULT = PlaneLayout()
    }
}

// In page units, x and y are the top left corner
data class Box(val x: Double, val y: Double, val w: Double, val h: Double) {
    fun contains(cx: Float, cy: Float) = cx >= x && cx <= x + w && cy >= y && cy <= y + h

    /** Without any overlap the size turns negative, and such a box contains nothing */
    fun within(other: Box): Box {
        val left = maxOf(x, other.x)
        val top = maxOf(y, other.y)
        return Box(left, top, minOf(x + w, other.x + other.w) - left, minOf(y + h, other.y + other.h) - top)
    }

    fun clippedTo(window: Box?) = window?.let(::within) ?: this

    fun overlaps(other: Box) = within(other).let { it.w > 0 && it.h > 0 }

    fun distanceSq(cx: Float, cy: Float, aspect: Double) = ((cx - x - w / 2) * aspect).pow(2) + (cy - y - h / 2).pow(2)
}

class PlaneView(val eye: Location, val fit: Double, val layout: PlaneLayout) {
    fun at(x: Double, y: Double, depth: Double = PlaneLayout.PLANE_DISTANCE) = layout.worldAt(eye, x, y, depth * fit)
    fun scale(scale: Float) = (scale * fit * layout.textZoom).toFloat()
}
