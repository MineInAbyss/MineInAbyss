package com.mineinabyss.features.advancements.menu.page

import kotlinx.serialization.Serializable

@Serializable
data class Glyphs(
    private val glyphs: Map<String, Glyph> = emptyMap(),
    val tiles: Map<String, List<Tile>> = emptyMap(),
) {
    operator fun get(name: String): Glyph? = glyphs[name]

    fun inFont(font: String) = glyphs.values.filter { it.font == font }

    companion object {
        const val PAD = 3
    }
}

@Serializable
data class Tile(val glyph: String, val x: Double, val y: Double, val w: Double, val h: Double)

@Serializable
data class Glyph(val font: String, val code: Int, val width: Int, val height: Int) {
    val text get() = String(Character.toChars(code))

    val fontWidth get() = FONT_HEIGHT * width / height

    val fontCenterX: Double
        get() {
            val advance = (0.5 + fontWidth).toInt() + 1
            return 1 - advance / 2.0 + fontWidth / 2
        }

    companion object {
        const val FONT_HEIGHT = 16.0
    }
}
