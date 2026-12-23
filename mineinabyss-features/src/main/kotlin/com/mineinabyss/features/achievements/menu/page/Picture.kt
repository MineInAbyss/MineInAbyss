package com.mineinabyss.features.achievements.menu.page

import com.mineinabyss.features.achievements.menu.ui.Screen
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sqrt

enum class PageLayer {
    FRONT, ICON, FRAME, LINE, SHADOW, FAINT, BACKGROUND;

    val distance get() = sqrt(Screen.DISTANCE * Screen.DISTANCE + ordinal * SPACING)

    private companion object {
        const val SPACING = 33.0
    }
}

data class Picture(
    val glyph: Glyph,
    val layer: PageLayer,
    val center: Point,
    val u: Point,
    val v: Point,
    val color: Int = 0xFFFFFF,
    val scrolls: Boolean = true,
    val lift: Double = 0.0,
) {
    fun transformation(scroll: Double): Transformation {
        val scale = BLOCKS_PER_PIXEL * layer.distance / Screen.DISTANCE
        val width = glyph.fontWidth * Screen.BLOCKS_PER_PIXEL
        val height = Glyph.FONT_HEIGHT * Screen.BLOCKS_PER_PIXEL
        val a = u.x * scale / width
        val b = -v.x * scale / height
        val c = -u.y * scale / width
        val d = v.y * scale / height

        val e = (a + d) / 2
        val f = (a - d) / 2
        val g = (c + b) / 2
        val h = (c - b) / 2
        val q = hypot(e, h)
        val r = hypot(f, g)
        val sum = atan2(h, e)
        val difference = if (r < q * 1e-6) 0.0 else atan2(g, f)

        val offset = glyph.fontCenterX * Screen.BLOCKS_PER_PIXEL
        val y = if (scrolls) center.y - scroll else center.y
        return Transformation(
            Vector3f(
                ((center.x - PageArea.SCREEN_WIDTH / 2) * scale - a * offset).toFloat(),
                ((PageArea.SCREEN_HEIGHT / 2 - y) * scale - c * offset).toFloat(),
                (Screen.DISTANCE - layer.distance + lift).toFloat(),
            ),
            Quaternionf().rotationZ(((sum + difference) / 2).toFloat()),
            Vector3f((q + r).toFloat(), (q - r).toFloat(), 1f),
            Quaternionf().rotationZ(((sum - difference) / 2).toFloat()),
        )
    }

    companion object {
        val BLOCKS_PER_PIXEL = 2 * Screen.HALF_HEIGHT / PageArea.SCREEN_HEIGHT

        fun upright(glyph: Glyph, layer: PageLayer, center: Point, w: Double, h: Double, color: Int = 0xFFFFFF): Picture {
            val pad = 2 * Glyphs.PAD
            return Picture(
                glyph, layer, center,
                Point(w * glyph.width / (glyph.width - pad), 0.0), Point(0.0, h * glyph.height / (glyph.height - pad)), color,
            )
        }
    }
}
