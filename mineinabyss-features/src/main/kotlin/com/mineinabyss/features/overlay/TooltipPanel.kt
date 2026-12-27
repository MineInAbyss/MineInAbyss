package com.mineinabyss.features.overlay

import com.mineinabyss.features.helpers.PackFonts
import com.mineinabyss.idofront.font.Space
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.ShadowColor
import kotlin.math.roundToInt

/** Cuts gui/sprites/tooltip/background.png and frame.png in the pack into cells */
private val FONT = Key.key("mineinabyss", "overlay_tooltip")
private const val CELL_WIDTH = 5

/** Cells of the 100 pixel textures between their corners, which are two cells wide and one high */
private const val INNER_COLUMNS = 16
private const val INNER_ROWS = 8

/** Cells of the texture's top edge, which are higher than a line by [TooltipPanel.overhang] */
private const val TOP_ROW = 0
private const val TOP_ROW_MULTILINE = 10

/** @property stretches Whether its mcmeta stretches the inside instead of repeating it */
private enum class Layer(val firstCell: Int, val stretches: Boolean) {
    BACKGROUND(0xE200, false),
    FRAME(0xE400, true);

    fun cell(row: Int, column: Int) = Char(firstCell + row * 0x20 + column)

    fun inner(i: Int, count: Int, cells: Int) = if (stretches) i * cells / count else i % cells
}

/**
 * The game's tooltip textures as one text, in which every glyph is a cell of them.
 * The client sorts the glyphs of a text by distance, so the translucent frame only ends up on the background because their cells cover each other exactly
 * @param fullWidth Pixels it has to cover, the number of cells only gets close to that
 */
internal class TooltipPanel(fullWidth: Int, textLines: Int) {
    private val advances = PackFonts.advances(FONT)
    private val columns = (fullWidth.toDouble() / CELL_WIDTH).roundToInt()
    private val innerColumns = columns - 4
    private val multiline = textLines > 1
    val width = columns * CELL_WIDTH
    val stretch = fullWidth.toDouble() / width
    val lines = textLines + 2

    /** Pixels the top edge reaches above the first line, the rest of the height is a multiple of the line height */
    val overhang = if (multiline) 4 else 2

    val text = Component.text((0 until lines).joinToString("\n", transform = ::line)).font(FONT).shadowColor(ShadowColor.none())

    private fun line(i: Int) = buildString {
        var pen = 0
        for (layer in Layer.entries) {
            val row = when (i) {
                0 -> if (multiline) TOP_ROW_MULTILINE else TOP_ROW
                lines - 1 -> INNER_ROWS + 1
                else -> 1 + layer.inner(i - 1, lines - 2, INNER_ROWS)
            }
            for (index in 0 until columns) {
                val column = when {
                    index < 2 -> index
                    index < innerColumns + 2 -> 2 + layer.inner(index - 2, innerColumns, INNER_COLUMNS)
                    else -> index - innerColumns + INNER_COLUMNS
                }
                val cell = layer.cell(row, column)
                // An empty cell only has the pixel after it
                val advance = advances[cell.code]?.takeIf { it > 1 } ?: continue
                append(Space.of(index * CELL_WIDTH - pen)).append(cell)
                pen = index * CELL_WIDTH + advance
            }
        }
        append(Space.of(width - pen))
    }
}
