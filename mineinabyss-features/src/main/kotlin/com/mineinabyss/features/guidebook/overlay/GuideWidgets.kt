package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideButton
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideLayer
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.MobEntry
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.guidebook.config.withName
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.PlaneElement
import me.clip.placeholderapi.PlaceholderAPI
import net.kyori.adventure.text.format.TextColor
import org.bukkit.entity.Player

private val placeholder = Regex("""\{([a-z_]+)}""")
private val trailingPlaceholder = Regex("""\s*\{([a-z_]+)}\s*$""")

internal val GuideLayer.colored get() = "<$color>$name"
internal val MobEntry.colored get() = "<$color>$name"

abstract class GuideWidgets(style: GuideStyle, images: GuideImages, protected val content: GuideContent) : PageLayout(style, images) {
    protected val c get() = style.colors
    protected val title get() = "<${c.title}>"
    protected val muted get() = "<${c.muted}>"
    protected val t get() = style.text

    protected fun chrome(ctx: PageContext, current: Tab): List<PlaneElement> {
        val dimmed = TextColor.fromHexString(c.dimmed)
        val tabs = Tab.entries.mapIndexed { i, tab ->
            val emote = Emotes.get(GuideAssets.tab(tab))
            val tabW = layout.textWidth(Emotes.width(emote), s.tab)
            val tabH = layout.textHeight(emote.height, s.tab)
            val glyph = Emotes.component(emote).let { if (tab == current) it else it.color(dimmed) }
            OverlayElement(
                l.tabOverlap - tabW, l.top + i * (tabH + l.tabSpacing), tabW, tabH, glyph, s.tab,
                label = content.tabTitle(tab), glyphHeight = emote.height, ascent = emote.ascent,
                depth = if (tab == current) GuideAssets.CHROME_DISTANCE else GuideAssets.BEHIND_PAGE_DISTANCE, scaleWithDepth = true,
            ) { ctx.openTab(tab) }
        }
        val nested = ctx.depth > 1
        val tag = Emotes.get(GuideAssets.TAG_BACK)
        val tagW = layout.textWidth(Emotes.width(tag), s.backTag)
        val tagH = layout.textHeight(tag.height, s.backTag)
        val back = OverlayElement(
            1 - tagW - l.backTag.x, 1 - l.backTag.y, tagW, tagH,
            Emotes.component(tag), s.backTag,
            label = if (nested) t.back else t.close,
            glyphHeight = tag.height, ascent = tag.ascent, depth = GuideAssets.CHROME_DISTANCE,
        ) { if (nested) ctx.back() else ctx.close() }
        return tabs + back
    }

    /** PlaceholderAPI runs on the template first, so values a player controls never reach it */
    protected fun fill(text: String, values: Map<String, String>, player: Player): String {
        val out = if (abyss.isPlaceholderApiLoaded) PlaceholderAPI.setPlaceholders(player, text) else text
        return placeholder.replace(out) { values[it.groupValues[1]] ?: it.value }
    }

    protected fun buttons(ctx: PageContext, buttons: List<GuideButton>, values: Map<String, String> = emptyMap()) = buttons.map { button ->
        val onClick = { button.actions.forEach { it.run(ctx) } }
        trailingPlaceholder.find(button.label)?.let { trailing ->
            val label = fill(button.label.removeRange(trailing.range), values, ctx.player)
            val value = fill(trailing.value.trim(), values, ctx.player)
            link(label, button.hint, onClick).copy(trailing = linkTrailing(trailing.groupValues[1], value))
        } ?: link(fill(button.label, values, ctx.player), button.hint, onClick)
    }

    protected fun layerColumn(
        ctx: PageContext, w: Double, selected: String,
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
