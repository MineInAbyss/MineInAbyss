package com.mineinabyss.features.overlay

import io.papermc.paper.inventory.tooltip.TooltipContext
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector2f
import org.joml.Vector3f

/** Text scale on a page of the reference size, tooltips are as big on every other page */
private const val SCALE = 0.32

/** Space between a tooltip and its element, in page heights */
private const val GAP = 0.012

/** Width by height, the server does not know the real one */
private const val NARROWEST_WINDOW = 4.0 / 3

/** Pixels between the text and the edge */
private const val PADDING = 4

/** Pixels the game leaves between the first line and the rest */
private const val TITLE_GAP = 2

/** Pixels between the text and the edge of the textures, which are transparent around the tooltip */
private const val INSET = 12

/** Between the cursor at 1.9 and GuideAssets.CHROME_DISTANCE */
private const val PANEL_DEPTH = 1.92
private const val TEXT_DEPTH = 1.91

/** Emojy takes the italics off the lore in every item it sends, so the game shows none in the inventory either */
internal fun ItemStack.tooltipFor(player: Player): List<Component> = clone()
    .apply { lore(lore()?.map { it.decoration(TextDecoration.ITALIC, false) }) }
    .computeTooltipLines(TooltipContext.create(), player)

internal fun OverlayScreen.tooltipOf(element: PlaneElement, anchor: Box): List<PlaneElement> {
    val lines = element.tooltip?.invoke()?.ifEmpty { null } ?: return emptyList()
    val textW = lines.maxOf(MinecraftFont::width)
    val textH = lines.size * MinecraftFont.LINE_HEIGHT + if (lines.size > 1) TITLE_GAP else 0
    val scale = (SCALE / layout.textZoom).toFloat()
    fun across(pixels: Number) = layout.textWidth(pixels, scale)
    fun down(pixels: Number) = layout.textHeight(pixels, scale)

    val w = across(textW + 2 * PADDING)
    // A line is 8 pixels of glyph and 2 of space to the next
    val h = down(textH - 2 + 2 * PADDING)
    val reach = minOf(0.5, NARROWEST_WINDOW / layout.scale / layout.aspect / 2)
    val x = (anchor.x + (anchor.w - w) / 2).coerceAtMost(maxOf(0.5 + reach, anchor.x + anchor.w) - w).coerceAtLeast(minOf(0.5 - reach, anchor.x))
    val screenTop = 0.5 - 0.5 / layout.scale
    val above = Box(x, anchor.y - GAP - h, w, h)
    val hasRoom = above.y >= screenTop && reserved?.overlaps(above) != true
    val y = if (hasRoom) above.y else (anchor.y + anchor.h + GAP).coerceAtMost(1 - screenTop - h)

    fun part(id: String, text: Component, textWidth: Int, textLines: Int, left: Double, top: Int, depth: Double, stretch: Double): TooltipPart {
        val partW = across((textWidth + 1) * stretch)
        val partH = down(textLines * MinecraftFont.LINE_HEIGHT)
        val at = Placement(x + across(left) + partW / 2, y + down(top) + partH / 2, partW, partH, depth)
        return TooltipPart("${element.key}:$id", text, textWidth, textLines, at)
    }

    val panel = TooltipPanel(textW + 2 * INSET, lines.size)
    val margin = PADDING - INSET
    val back = part("panel", panel.text, panel.width, panel.lines, margin - panel.stretch, margin - 1 + panel.overhang, PANEL_DEPTH, panel.stretch)

    fun text(id: String, lines: List<Component>, top: Int) =
        part(id, Component.join(JoinConfiguration.newlines(), lines), lines.maxOf(MinecraftFont::width), lines.size, PADDING - 1.0, top, TEXT_DEPTH, stretch = 1.0)
    val title = text("title", lines.take(1), PADDING - 1)
    val rest = lines.drop(1).ifEmpty { return listOf(back, title) }
    return listOf(back, title, text("rest", rest, PADDING - 1 + MinecraftFont.LINE_HEIGHT + TITLE_GAP))
}

/** A text display stretched until its background, which reaches one pixel around the text, would cover the placement */
private class TooltipPart(
    id: String,
    private val text: Component,
    private val textWidth: Int,
    private val lines: Int,
    placement: Placement,
) : RetainedElement<TextDisplay>("tooltip:$id", placement) {
    override fun create(at: Location, player: Player, configure: TextDisplay.() -> Unit) = at.spawnText(player, text) {
        isShadowed = true
        alignment = TextDisplay.TextAlignment.LEFT
        lineWidth = Int.MAX_VALUE
        configure()
    }

    override fun redraw(display: TextDisplay) = display.text(text)

    override fun transformation(at: Vector3f, size: Vector2f, eye: Float): Transformation {
        val pixel = PlaneLayout.TEXT_PIXEL.toFloat()
        val scale = Vector3f(size.x / ((textWidth + 1) * pixel), size.y / (lines * MinecraftFont.LINE_HEIGHT * pixel), 1f)
        // The client leaves one pixel more on the right of the display's position than on the left
        return Transformation(at.sub(scale.x * pixel / 2, size.y / 2, 0f), Quaternionf(), scale, Quaternionf())
    }
}
