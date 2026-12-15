package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.emojy.config.Emote
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.idofront.textcomponents.miniMsg
import org.bukkit.entity.TextDisplay

private val tagsAndEmotes = Regex("<[^>]+>|:[a-z0-9_]+:")
private val tags = Regex("<[^>]+>")
private val soleEmote = Regex(":([a-z0-9_]+):")
private val leadingEmote = Regex("""^\s*:([a-z0-9_]+):\s*""")

/** A colon glued to a word is part of a tag like <font:ns:key> */
private val standaloneEmote = Regex("(?<!\\w):[a-z0-9_]+:")

internal fun String.withoutTags() = replace(tagsAndEmotes, "").trim()

abstract class PageLayout(protected val style: GuideStyle, protected val images: GuideImages) {
    protected val s get() = style.scales
    protected val l get() = style.layout
    protected val ink get() = "<${style.colors.ink}>"
    private val link get() = "<${style.colors.link}><i>"
    protected val layout = images.layout

    data class Block(
        val lines: List<String>,
        val scale: Float,
        val label: String? = null,
        val trailing: Trailing? = null,
        val centerAsGroup: Boolean = false,
        val onClick: (() -> Unit)? = null,
    )

    /** A cell that is only an emote, drawn at the emote's own height rather than a text line's */
    private val Block.icon get() = lines.singleOrNull()?.replace(tags, "")?.trim()
        ?.let { soleEmote.matchEntire(it) }?.groupValues?.get(1)?.let(Emotes::find)

    class Trailing(val id: String, val text: String)

    protected fun heading(text: String) = Block(listOf(text), s.heading)
    protected fun body(text: String) = body(listOf(text))
    protected fun body(paragraphs: List<String>) = Block(paragraphs, s.body)
    protected fun small(text: String, label: String? = null, onClick: (() -> Unit)? = null) = Block(listOf(text), s.small, label, onClick = onClick)
    protected fun link(text: String, label: String? = null, onClick: () -> Unit) =
        Block(listOf("$link${upright(text)}"), s.body, label ?: text.withoutTags(), onClick = onClick)
    protected fun linkTrailing(id: String, text: String) = Trailing(id, "$link${upright(text)}")

    private fun upright(text: String) = text.replace(standaloneEmote) { "<italic:false>${it.value}</italic>" }

    protected fun lineHeight(scale: Float) = layout.textHeight(MinecraftFont.LINE_HEIGHT, scale)

    protected fun column(x: Double, top: Double, w: Double, vararg blocks: Block, gap: Double = l.blockGap, center: Boolean = false) =
        column(x, top, w, blocks.asList(), gap, center)

    /** The display is centred on its widest line even when left aligned */
    protected fun column(x: Double, top: Double, w: Double, blocks: List<Block>, gap: Double = l.blockGap, center: Boolean = false): List<OverlayElement> {
        var y = top
        return blocks.flatMap { block ->
            val built = (if (center && block.centerAsGroup) iconRows(x, y, w, block) else null) ?: textBlock(x, y, w, block, center)
            y = built.maxOf { it.bottom } + lineHeight(block.scale) * gap
            built
        }
    }

    private fun textBlock(x: Double, y: Double, w: Double, block: Block, center: Boolean): List<OverlayElement> {
        val width = layout.widthInPixels(w, block.scale).toInt()
        val lines = block.lines.flatMap { if (it.isEmpty()) listOf("") else MinecraftFont.wrap(it, width) }
        val widest = lines.maxOfOrNull { MinecraftFont.widthWithTags(it) } ?: 0
        val h = layout.textHeight(MinecraftFont.LINE_HEIGHT * lines.size, block.scale)
        val text = lines.joinToString("\n") { "$ink$it" }.miniMsg()
        val centred = center && !block.centerAsGroup
        val alignment = if (centred) TextDisplay.TextAlignment.CENTER else TextDisplay.TextAlignment.LEFT
        val visualW = if (centred) w else layout.textWidth(widest, block.scale).coerceAtMost(w)
        val left = if (center && block.centerAsGroup) x + (w - visualW) / 2 else x
        val element = OverlayElement(
            left, y, x + w - left, h, text, block.scale,
            lineWidth = width + MinecraftFont.WRAP_SLACK,
            alignment = alignment,
            label = block.label,
            visualW = visualW,
            hit = block.trailing?.let { Box(x, y, w, h) },
            onClick = block.onClick,
        )
        val trailing = block.trailing?.let { trailing(it, left + visualW, y, x + w - left - visualW, h, block.scale) }
        return listOfNotNull(element, trailing)
    }

    /** Leading emotes sit in a slot as wide as the widest of them, since emote glyphs differ in width and would shift the text after them */
    private fun iconRows(x: Double, top: Double, w: Double, block: Block): List<OverlayElement>? {
        val rows = block.lines.ifEmpty { return null }.map { line ->
            val match = leadingEmote.find(line) ?: return null
            val emote = Emotes.find(match.groupValues[1]) ?: return null
            emote to line.substring(match.range.last + 1)
        }
        val slot = rows.maxOf { (emote, _) -> Emotes.width(emote) } + MinecraftFont.SPACE_WIDTH
        val widest = rows.maxOf { (_, text) -> MinecraftFont.widthWithTags(text) }
        val left = x + (w - layout.textWidth(slot + widest, block.scale)) / 2
        val lineH = lineHeight(block.scale)
        val icons = rows.mapIndexed { i, (emote, _) ->
            image(left, top + i * lineH, layout.textWidth(Emotes.width(emote), block.scale), emote, block.scale)
        }
        val textX = left + layout.textWidth(slot, block.scale)
        return icons + column(textX, top, x + w - textX, Block(rows.map { it.second }, block.scale))
    }

    /** Every cell shares the scale that fits the widest word, since wrap cuts a word too wide for its cell mid-word */
    protected fun grid(x: Double, top: Double, w: Double, columns: Int, cells: List<Block>): List<OverlayElement> {
        if (cells.isEmpty()) return emptyList()
        val gapW = l.slotGap / layout.aspect
        val cellW = (w - gapW * (columns - 1)) / columns
        val widestWord = cells.flatMap { it.lines }.flatMap { it.split(' ') }.maxOf(MinecraftFont::widthWithTags)
        val scale = layout.scaleToFit(cellW, widestWord, s.compact)
        var rowTop = top
        return cells.chunked(columns).flatMap { row ->
            fun build(i: Int, y: Double) = cell(x + i * (cellW + gapW), y, cellW, row[i], scale)
            val heights = row.indices.map { i -> build(i, rowTop).maxOf { it.bottom } - rowTop }
            val rowH = heights.max()
            val built = row.indices.flatMap { build(it, rowTop + (rowH - heights[it]) / 2) }
            rowTop += rowH + l.slotGap
            built
        }
    }

    private fun cell(x: Double, y: Double, w: Double, block: Block, scale: Float): List<OverlayElement> {
        val emote = block.icon ?: return column(x, y, w, block.copy(scale = scale), center = true)
        return listOf(image(x, y, w, emote, layout.scaleToFit(w, Emotes.width(emote), s.button), block.label, block.onClick))
    }

    private fun trailing(trailing: Trailing, x: Double, y: Double, w: Double, h: Double, scale: Float): OverlayElement {
        val gap = layout.textWidth(MinecraftFont.SPACE_WIDTH, scale)
        return OverlayElement(
            x + gap, y, w - gap, h, "$ink${trailing.text}".miniMsg(), scale,
            alignment = TextDisplay.TextAlignment.LEFT,
            visualW = layout.textWidth(MinecraftFont.widthWithTags(trailing.text), scale),
            id = "trailing:${trailing.id}",
        )
    }

    protected fun image(
        x: Double, y: Double, w: Double, emote: Emote, scale: Float = s.image,
        label: String? = null, onClick: (() -> Unit)? = null,
    ): OverlayElement {
        val gw = layout.textWidth(Emotes.width(emote), scale)
        return OverlayElement(
            x + (w - gw) / 2, y, gw, layout.textHeight(emote.height, scale), Emotes.component(emote), scale,
            label = label, glyphHeight = emote.height, ascent = emote.ascent, onClick = onClick,
        )
    }

    protected fun belowImage(image: String?) = l.top + (image?.let(images::height)?.plus(l.imageGap) ?: 0.0)

    /** Lays the content out at the scrolled top, and the page shader clips text to the clip rows */
    protected fun scrolled(ctx: PageContext, top: Double, build: (top: Double) -> List<OverlayElement>): List<OverlayElement> {
        val state = ctx.state
        val all = build(top)
        val contentBottom = all.maxOfOrNull { it.bottom } ?: top
        val visibleBottom = l.clipBottom - l.scrollMargin
        state.maxScroll = (contentBottom - visibleBottom).coerceIn(0.0, GuideAssets.MAX_SCROLL)
        state.scroll = state.scroll.coerceIn(0.0, state.maxScroll)
        val shifted = if (state.scroll > 0.0) build(top - state.scroll) else all
        return shifted.filter { it.bottom > l.clipTop && it.y < l.clipBottom }
    }
}
