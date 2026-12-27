package com.mineinabyss.features.helpers

import com.mineinabyss.packy.config.packy
import net.kyori.adventure.key.Key
import team.unnamed.creative.font.BitMapFontProvider
import team.unnamed.creative.font.Font
import team.unnamed.creative.font.SpaceFontProvider
import java.util.concurrent.ConcurrentHashMap
import javax.imageio.ImageIO

/** Text widths in GUI pixels for fonts in Packy's required templates, measured the way the client lays them out */
object PackFonts {
    private val tables = ConcurrentHashMap<Key, Pair<Font, Map<Int, Int>>>()

    /** Width from the first pixel to the last, without the gap after the final character */
    fun width(font: Key, text: String): Int {
        val table = advances(font)
        return text.codePoints().map { table[it] ?: 0 }.sum() - 1
    }

    /** How far each character moves the next one, empty until Packy has merged its required templates */
    fun advances(font: Key): Map<Int, Int> {
        val current = packy.defaultPack.font(font) ?: return emptyMap()
        // Packy reads its fonts anew when it rebuilds the pack, and an unchanged font can come with a changed texture
        tables[font]?.let { (measured, table) -> if (measured === current) return table }
        return load(current)?.also { tables[font] = current to it } ?: emptyMap()
    }

    // Null while a texture is still missing, so an early call is not cached
    private fun load(font: Font): Map<Int, Int>? {
        val table = mutableMapOf<Int, Int>()
        font.providers().forEach { provider ->
            when (provider) {
                is SpaceFontProvider -> provider.advances().forEach { (char, advance) -> table.putIfAbsent(char.codePointAt(0), advance) }
                is BitMapFontProvider -> bitmap(provider)?.forEach { (char, advance) -> table.putIfAbsent(char, advance) } ?: return null
            }
        }
        return table
    }

    // The client trims transparent columns off the right of each glyph, scales it to the font height and moves one pixel past it
    private fun bitmap(provider: BitMapFontProvider): Map<Int, Int>? {
        val texture = packy.defaultPack.texture(provider.file()) ?: return null
        val image = ImageIO.read(texture.data().toByteArray().inputStream())
        val rows = provider.characters().map { it.codePoints().toArray() }
        val cellWidth = image.width / rows.maxOf { it.size }
        val cellHeight = image.height / rows.size
        val scale = provider.height() / cellHeight.toDouble()
        return rows.flatMapIndexed { row, chars ->
            chars.mapIndexed { column, char ->
                val opaque = (cellWidth - 1 downTo 0).firstOrNull { x ->
                    (0 until cellHeight).any { y -> image.getRGB(column * cellWidth + x, row * cellHeight + y) ushr 24 != 0 }
                }
                val width = if (opaque == null) 0 else opaque + 1
                char to (0.5 + width * scale).toInt() + 1
            }
        }.filter { (char, _) -> char != 0 }.toMap()
    }
}
