package com.mineinabyss.features.overlay

import com.mineinabyss.idofront.textcomponents.miniMsg
import net.kyori.adventure.text.Component
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.ItemStack

private const val ITEM_PIXELS = 16

/** Tilted items reach up to about 0.16 out of their depth, and the guidebook only clips what is behind GuideAssets.UNCLIPPED_NEAR */
private const val ITEM_DEPTH = 2.15

private val leadingEmote = Regex("""^\s*:([a-z0-9_]+):\s*""")

/**
 * @property centerAsGroup In a centred column, keeps the lines left aligned to each other
 * @property row Takes the place of the lines, side by side and wrapped like words, each an element of its own
 * @property item In a row, takes the place of the lines
 */
data class TextBlock(
    val lines: List<String>,
    val scale: Float,
    val label: String? = null,
    val centerAsGroup: Boolean = false,
    val tooltip: (() -> List<Component>)? = null,
    val row: List<TextBlock> = emptyList(),
    val item: ItemStack? = null,
    val onClick: (() -> Unit)? = null,
)

/** @property ink MiniMessage colour tag for text without its own */
class TextColumn(private val layout: PlaneLayout, private val ink: String = "") {
    /** @param gap Space between blocks, in lines of the block's scale */
    fun build(x: Double, top: Double, w: Double, blocks: List<TextBlock>, gap: Double, center: Boolean = false): List<PlaneElement> {
        var y = top
        return blocks.flatMap { block ->
            val built = when {
                block.row.isNotEmpty() -> row(x, y, w, block.row)
                center && block.centerAsGroup -> iconRows(x, y, w, block)
                else -> null
            } ?: listOf(textBlock(x, y, w, block, center))
            y = built.maxOf { it.bottom } + layout.textHeight(MinecraftFont.LINE_HEIGHT, block.scale) * gap
            built
        }
    }

    private fun row(x: Double, top: Double, w: Double, blocks: List<TextBlock>): List<PlaneElement> {
        var left = x
        var y = top
        var bottom = top
        val textInset = if (blocks.any { it.item != null }) (ITEM_PIXELS - MinecraftFont.ASCENT) / 2 else 0
        return blocks.mapIndexed { i, block ->
            val itemH = layout.textHeight(ITEM_PIXELS, block.scale)
            val width = if (block.item != null) itemH / layout.aspect
            else layout.textWidth(block.lines.maxOf(MinecraftFont::widthWithTags) + 1, block.scale).coerceAtMost(w)
            if (left + width > x + w) {
                left = x
                y = bottom
            }
            val element = if (block.item != null) {
                val placement = Placement(left + width / 2, y + itemH / 2, width, itemH, ITEM_DEPTH)
                ItemElement("row:$i", block.item, placement, tooltip = block.tooltip)
            } else textBlock(left, y + layout.textHeight(textInset, block.scale), width, block, center = false)
            left += width + layout.textWidth(MinecraftFont.SPACE_WIDTH - 1, block.scale)
            bottom = maxOf(bottom, element.bottom)
            element
        }
    }

    private fun textBlock(x: Double, y: Double, w: Double, block: TextBlock, center: Boolean): OverlayElement {
        val width = layout.widthInPixels(w, block.scale).toInt()
        val lines = block.lines.flatMap { MinecraftFont.wrap(it, width) }
        val widest = lines.maxOfOrNull { MinecraftFont.widthWithTags(it) } ?: 0
        val centred = center && !block.centerAsGroup
        // The display is centred on its widest line even when left aligned
        val visualW = if (centred) w else layout.textWidth(widest, block.scale).coerceAtMost(w)
        val left = if (center && block.centerAsGroup) x + (w - visualW) / 2 else x
        return OverlayElement(
            left, y, x + w - left, layout.textHeight(MinecraftFont.LINE_HEIGHT * lines.size, block.scale),
            lines.joinToString("\n") { "$ink$it" }.miniMsg(), block.scale,
            lineWidth = width + MinecraftFont.WRAP_SLACK,
            alignment = if (centred) TextDisplay.TextAlignment.CENTER else TextDisplay.TextAlignment.LEFT,
            label = block.label,
            visualW = visualW,
            tooltip = block.tooltip,
            onClick = block.onClick,
        )
    }

    /** Leading emotes sit in a slot as wide as the widest of them, since emote glyphs differ in width and would shift the text after them */
    private fun iconRows(x: Double, top: Double, w: Double, block: TextBlock): List<OverlayElement>? {
        val rows = block.lines.ifEmpty { return null }.map { line ->
            val match = leadingEmote.find(line) ?: return null
            val emote = Emotes.find(match.groupValues[1]) ?: return null
            emote to line.substring(match.range.last + 1)
        }
        val slot = rows.maxOf { (emote, _) -> Emotes.width(emote) } + MinecraftFont.SPACE_WIDTH
        val widest = rows.maxOf { (_, text) -> MinecraftFont.widthWithTags(text) }
        val left = x + (w - layout.textWidth(slot + widest, block.scale)) / 2
        val lineH = layout.textHeight(MinecraftFont.LINE_HEIGHT, block.scale)
        val icons = rows.mapIndexed { i, (emote, _) -> layout.emoteElement(emote, block.scale, left, top + i * lineH) }
        val textX = left + layout.textWidth(slot, block.scale)
        return icons + textBlock(textX, top, x + w - textX, TextBlock(rows.map { it.second }, block.scale), center = false)
    }
}
