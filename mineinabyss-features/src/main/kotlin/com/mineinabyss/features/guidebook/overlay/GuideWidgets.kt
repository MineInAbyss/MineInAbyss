package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.emojy.config.Emote
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideButton
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideLayer
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.MobEntry
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.TextBlock
import com.mineinabyss.features.overlay.TextColumn
import com.mineinabyss.features.overlay.emoteElement
import me.clip.placeholderapi.PlaceholderAPI
import net.kyori.adventure.text.format.TextColor
import org.bukkit.entity.Player

private val placeholder = Regex("""\{([a-z_]+)}""")
private val tagsAndEmotes = Regex("<[^>]+>|:[a-z0-9_]+:")
private val tags = Regex("<[^>]+>")
private val soleEmote = Regex(":([a-z0-9_]+):")

/** A colon glued to a word is part of a tag like <font:ns:key> */
private val standaloneEmote = Regex("(?<!\\w):[a-z0-9_]+:")

internal val GuideLayer.colored get() = "<$color>$name"
internal val MobEntry.colored get() = "<$color>$name"
internal fun String.withoutTags() = replace(tagsAndEmotes, "").trim()

/** A cell that is only an emote, drawn at the emote's own height rather than a text line's */
private val TextBlock.icon get() = lines.singleOrNull()?.replace(tags, "")?.trim()
    ?.let { soleEmote.matchEntire(it) }?.groupValues?.get(1)?.let(Emotes::find)

abstract class GuideWidgets(protected val style: GuideStyle, protected val images: GuideImages, protected val content: GuideContent) {
    protected val s get() = style.scales
    protected val l get() = style.layout
    protected val c get() = style.colors
    protected val t get() = style.text
    protected val ink get() = "<${c.ink}>"
    protected val title get() = "<${c.title}>"
    protected val muted get() = "<${c.muted}>"
    protected val layout = images.layout
    private val columns = TextColumn(layout, ink)
    private val clip = Box(0.0, l.clipTop, 1.0, l.clipBottom - l.clipTop)

    protected fun chrome(ctx: OverlayBook.Screen, current: Tab): List<PlaneElement> {
        val dimmed = TextColor.fromHexString(c.dimmed)
        val tabs = Tab.entries.mapIndexed { i, tab ->
            val emote = Emotes.get(GuideAssets.tab(tab))
            layout.emoteElement(
                emote, s.tab,
                l.tabOverlap, l.top + i * (layout.textHeight(emote.height, s.tab) + l.tabSpacing), anchorX = 1.0,
                color = if (tab == current) null else dimmed,
                label = content.tabTitle(tab),
                depth = if (tab == current) GuideAssets.CHROME_DISTANCE else GuideAssets.BEHIND_PAGE_DISTANCE, scaleWithDepth = true,
            ) { ctx.openTab(tab) }
        }
        val back = layout.emoteElement(
            Emotes.get(GuideAssets.TAG_BACK), s.backTag,
            1 - l.backTag.x, 1 - l.backTag.y, anchorX = 1.0,
            label = if (ctx.nested) t.back else t.close,
            depth = GuideAssets.CHROME_DISTANCE,
            onClick = ctx::back,
        )
        return tabs + back
    }

    protected fun heading(text: String) = TextBlock(listOf(text), s.heading)
    protected fun body(text: String) = body(listOf(text))
    protected fun body(paragraphs: List<String>) = TextBlock(paragraphs, s.body)
    protected fun small(text: String, label: String? = null, onClick: (() -> Unit)? = null) = TextBlock(listOf(text), s.small, label, onClick = onClick)
    protected fun link(text: String, label: String? = null, onClick: () -> Unit): TextBlock {
        val upright = text.replace(standaloneEmote) { "<italic:false>${it.value}</italic>" }
        return TextBlock(listOf("<${c.link}><i>$upright"), s.body, label ?: text.withoutTags(), onClick = onClick)
    }

    protected fun lineHeight(scale: Float) = layout.textHeight(MinecraftFont.LINE_HEIGHT, scale)

    protected fun column(x: Double, top: Double, w: Double, block: TextBlock, center: Boolean = false) =
        column(x, top, w, listOf(block), center = center)

    protected fun column(x: Double, top: Double, w: Double, blocks: List<TextBlock>, gap: Double = l.blockGap, center: Boolean = false) =
        columns.build(x, top, w, blocks, gap, center)

    /** Every cell shares the scale that fits the widest word, since wrap cuts a word too wide for its cell mid-word */
    protected fun grid(x: Double, top: Double, w: Double, columns: Int, cells: List<TextBlock>): List<PlaneElement> {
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

    private fun cell(x: Double, y: Double, w: Double, block: TextBlock, scale: Float): List<PlaneElement> {
        val emote = block.icon ?: return column(x, y, w, block.copy(scale = scale), center = true)
        return listOf(image(x, y, w, emote, layout.scaleToFit(w, Emotes.width(emote), s.button), block.label, block.onClick))
    }

    protected fun image(
        x: Double, y: Double, w: Double, emote: Emote, scale: Float = s.image,
        label: String? = null, onClick: (() -> Unit)? = null,
    ) = layout.emoteElement(emote, scale, x + w / 2, y, anchorX = 0.5, label = label, onClick = onClick)

    protected fun belowImage(image: String?) = l.top + (image?.let(images::height)?.plus(l.imageGap) ?: 0.0)

    /** Lays the content out at the scrolled top, and the page shader clips text to the clip rows */
    protected fun scrolled(ctx: OverlayBook.Screen, top: Double, build: (top: Double) -> List<OverlayElement>): List<OverlayElement> {
        val state = ctx.state
        val all = build(top)
        val contentBottom = all.maxOfOrNull { it.bottom } ?: top
        val visibleBottom = l.clipBottom - l.scrollMargin
        state.maxScroll = (contentBottom - visibleBottom).coerceIn(0.0, GuideAssets.MAX_SCROLL)
        state.scroll = state.scroll.coerceIn(0.0, state.maxScroll)
        val shifted = if (state.scroll > 0.0) build(top - state.scroll) else all
        return shifted.filter { it.bottom > l.clipTop && it.y < l.clipBottom }.map { it.clipTo(clip) }
    }

    /** PlaceholderAPI runs on the template first, so values a player controls never reach it */
    protected fun fill(text: String, values: Map<String, String>, player: Player): String {
        val out = if (abyss.isPlaceholderApiLoaded) PlaceholderAPI.setPlaceholders(player, text) else text
        return placeholder.replace(out) { values[it.groupValues[1]] ?: it.value }
    }

    protected fun buttons(ctx: OverlayBook.Screen, buttons: List<GuideButton>, values: Map<String, String> = emptyMap()) = buttons.map { button ->
        link(fill(button.label, values, ctx.player), button.hint) { button.actions.forEach { it.run(ctx) } }
    }

    protected fun layerColumn(
        ctx: OverlayBook.Screen, w: Double, selected: String,
        known: Set<String>? = null, dimUnselected: Boolean = true, onSelect: (String) -> Unit,
    ): List<PlaneElement> {
        val current = ctx.player.location.layer?.id
        val blocks = content.layers.layers.map { layer ->
            if (known != null && layer.id !in known) return@map small("$muted${content.layers.unknownLayer}")
            val marker = if (layer.id == current && t.hereMarker.isNotEmpty()) " ${ctx.withName(t.hereMarker)}" else ""
            val whistle = layer.whistle?.let { ":$it: " }.orEmpty()
            val color = when {
                layer.id == selected -> "<${layer.color}><b>"
                dimUnselected -> muted
                else -> "<${layer.color}>"
            }
            small("$whistle$color${layer.label}$marker", label = layer.name) { onSelect(layer.id) }
        }
        return column(l.leftX, l.top + l.headingGap, w, blocks, gap = l.compactGap)
    }
}
