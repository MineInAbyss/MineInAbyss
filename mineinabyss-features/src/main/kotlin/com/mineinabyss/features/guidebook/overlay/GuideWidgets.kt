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
import com.mineinabyss.features.overlay.Placement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.SpriteElement
import com.mineinabyss.features.overlay.TextBlock
import com.mineinabyss.features.overlay.TextColumn
import com.mineinabyss.features.overlay.emoteElement
import com.mineinabyss.idofront.textcomponents.miniMsg
import me.clip.placeholderapi.PlaceholderAPI
import net.kyori.adventure.text.format.TextColor
import org.bukkit.OfflinePlayer

private val placeholder = Regex("""\{([a-z_]+)}""")

private const val SCROLL_HANDLE_HEIGHT = 0.06

/** A colon glued to a word is part of a tag like <font:ns:key> */
private val standaloneEmote = Regex("(?<!\\w):[a-z0-9_]+:")

internal val GuideLayer.colored get() = "<$color>$name"
internal val MobEntry.colored get() = "<$color>$name"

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
        val tabs = ctx.tabs.mapIndexed { i, tab ->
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
        return TextBlock(listOf("<${c.link}><i>$upright"), s.body, label, onClick = onClick)
    }

    protected fun Box.at(depth: Double) = Placement(x + w / 2, y + h / 2, w, h, depth)

    protected fun lineHeight(scale: Float) = layout.textHeight(MinecraftFont.LINE_HEIGHT, scale)

    protected fun column(x: Double, top: Double, w: Double, block: TextBlock, center: Boolean = false) =
        column(x, top, w, listOf(block), center = center)

    protected fun column(x: Double, top: Double, w: Double, blocks: List<TextBlock>, gap: Double = l.blockGap, center: Boolean = false) =
        columns.build(x, top, w, blocks, gap, center)

    protected fun image(
        x: Double, y: Double, w: Double, emote: Emote, scale: Float = s.image,
        label: String? = null, onClick: (() -> Unit)? = null,
    ) = layout.emoteElement(emote, scale, x + w / 2, y, anchorX = 0.5, label = label, onClick = onClick)

    protected fun scaleOf(emote: Emote, height: Double) = (height / layout.textHeight(emote.height, 1f)).toFloat()

    /** Fills the height of the area and is centred in its width */
    protected fun artwork(emote: Emote, area: Box, depth: Double, id: String? = null, label: String? = null) =
        layout.emoteElement(emote, scaleOf(emote, area.h), area.x + area.w / 2, area.y, anchorX = 0.5, label = label, depth = depth, scaleWithDepth = true, id = id)

    /** The spare pixel keeps a column this wide from wrapping the text */
    protected val TextBlock.width get() = layout.textWidth(lines.maxOf(MinecraftFont::widthWithTags) + 1, scale)

    protected fun belowImage(image: String?) = l.top + (image?.let(images::height)?.plus(l.imageGap) ?: 0.0)

    /** All of the content is shown at once, since the page shader hides what is outside the clip rows */
    protected fun scrolled(ctx: OverlayBook.Screen, elements: List<PlaneElement>, window: Box = clip): List<PlaneElement> {
        val state = ctx.state
        val visibleBottom = window.y + window.h - l.scrollMargin
        state.maxScroll = (elements.maxOf { it.bottom } - visibleBottom).coerceIn(0.0, GuideAssets.MAX_SCROLL)
        if (state.scroll.target > state.maxScroll) state.scroll.jumpTo(state.maxScroll)
        return elements.onEach { it.follow(state.scroll, window) }
    }

    /** Drawn over the clip rows */
    protected fun pinned(text: String, y: Double, scale: Float) = OverlayElement(
        l.rightX, y, layout.textWidth(MinecraftFont.widthWithTags(text), scale), lineHeight(scale), text.miniMsg(), scale,
        depth = GuideAssets.CHROME_DISTANCE, scaleWithDepth = true,
    )

    protected fun scrollbar(state: BookState, area: Box, handle: Emote? = null): List<PlaneElement> {
        if (state.maxScroll == 0.0) return emptyList()

        val grip = area.copy(h = SCROLL_HANDLE_HEIGHT)
        return listOf(
            SpriteElement("scrollbar", Emotes.get(GuideAssets.SCROLL_LINE), area.at(GuideAssets.CHROME_BACK_DISTANCE), TextColor.fromHexString(c.scrollbar)),
            artwork(handle ?: Emotes.get(GuideAssets.SCROLL_HANDLE), grip, GuideAssets.CHROME_DISTANCE, id = "scrollbar:handle")
                .slide(state.scroll, dx = 0.0, dy = (area.h - grip.h) / state.maxScroll),
        )
    }

    /** PlaceholderAPI runs on the template first, so values a player controls never reach it */
    protected fun fill(text: String, values: Map<String, String>, player: OfflinePlayer): String {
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
            small("$whistle$color${layer.label}$marker", label = layer.name.takeIf { it != layer.label }) { onSelect(layer.id) }
        }
        return column(l.leftX, l.top + l.headingGap, w, blocks, gap = l.compactGap)
    }
}
