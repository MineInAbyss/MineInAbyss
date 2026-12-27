package com.mineinabyss.features.advancements.map

import com.mineinabyss.emojy.config.Emote
import com.mineinabyss.features.advancements.NodeState
import com.mineinabyss.features.guidebook.overlay.GuideAssets
import com.mineinabyss.features.helpers.ShorthandItemStack
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.ItemElement
import com.mineinabyss.features.overlay.Placement
import com.mineinabyss.features.overlay.PlaneLayout
import com.mineinabyss.features.overlay.SpriteElement
import com.mineinabyss.features.overlay.emoteElement
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import kotlin.math.abs

/** Aspect, scale, clip rows and marker position are repeated in the post effect */
internal val LAYOUT = PlaneLayout(aspect = 1.1, scale = 1.0)
internal val WINDOW = Box(0.0, 0.0, 1.0, 1.0)
private const val MARKER_Y = 0.045

/** One pixel of a 1080p screen. Art gets uneven pixels at any size but its own, and items at any size but a multiple of 16 */
private const val PIXEL = 1 / 1080.0

private const val PLUS_SIZE = 36 * PIXEL
private const val LINE_WIDTH = 8 * PIXEL
private const val SCROLL_BAR_X = 0.955

/** Keeps the scroll bar between the corner art of the page */
private const val SCROLL_BAR_MARGIN = 0.23

/** Tilted items reach up to 0.05 out of their depth */
private const val ICON_DEPTH = 2.02
private const val FRAME_DEPTH = 2.08
private const val LIT_DEPTH = 2.1
private const val FAINT_DEPTH = 2.12

private val FAINT = TextColor.color(0x5c5866)
private val LOCKED_TINT = TextColor.color(0x7a7a7a)

private val NodeFrame.size
    get() = PIXEL * when (this) {
        NodeFrame.TANGENT -> 68
        NodeFrame.BASE -> 96
        NodeFrame.MILESTONE -> 128
    }
private val NodeFrame.iconSize
    get() = PIXEL * when (this) {
        NodeFrame.MILESTONE -> 64
        NodeFrame.TANGENT -> 32
        NodeFrame.BASE -> 48
    }

private fun square(at: Point, size: Double, depth: Double) = Placement(at.x, at.y, size / LAYOUT.aspect, size, depth)

/** Drawn lines get ragged when squeezed, so there is one for each range of lengths */
private fun lineArt(at: Placement): Emote {
    val width = at.width * LAYOUT.aspect
    val length = maxOf(width, at.height)
    val size = when {
        length < 0.085 -> "_short"
        length < 0.19 -> ""
        else -> "_long"
    }
    val direction = if (width < at.height) "_down" else ""
    return Emotes.get("advancement_line$size$direction")
}

private fun artOf(frame: NodeFrame, state: NodeState) =
    "advancement_${frame.name.lowercase()}" + if (state == NodeState.COMPLETED) "_completed" else ""

internal class NodeSprite(
    id: String,
    at: Point,
    item: ShorthandItemStack?,
    frame: NodeFrame,
    state: NodeState,
    override val tooltip: () -> List<Component>,
    override val onClick: (() -> Unit)?,
) : SpriteElement(id, Emotes.get(artOf(frame, state)), square(at, frame.size, FRAME_DEPTH), LOCKED_TINT.takeIf { state == NodeState.LOCKED }) {
    private val icon = item?.toItemStackOrNull()?.let { ItemElement(id, it, square(at, frame.iconSize, ICON_DEPTH)) }
    val elements = listOfNotNull(this, icon)

    override fun hover(on: Boolean) {
        super.hover(on)
        icon?.hover(on)
    }
}

internal fun lines(pageId: String, page: MapPage, shown: Set<String>, states: Map<String, NodeState>) = page.lines.flatMapIndexed { i, line ->
    val sources = page.sources(line)
    if (sources.none { it in shown } || page.targets(line).none { it in shown }) return@flatMapIndexed emptyList()

    val lit = sources.all { states[it] == NodeState.COMPLETED }
    val color = if (lit) null else FAINT
    val depth = if (lit) LIT_DEPTH else FAINT_DEPTH
    val segments = page.path(line).zipWithNext().mapIndexed { part, (a, b) ->
        // Reaching over both ends by half a line fills the corners
        val at = Placement((a.x + b.x) / 2, (a.y + b.y) / 2, abs(a.x - b.x) + LINE_WIDTH / LAYOUT.aspect, abs(a.y - b.y) + LINE_WIDTH, depth)
        SpriteElement("$pageId:line:$i:$part", lineArt(at), at, color)
    }
    val plus = page.joints[line.from]?.takeIf { it.plus }?.let { joint ->
        SpriteElement("$pageId:plus:$i", Emotes.get("advancement_plus"), square(joint.at, PLUS_SIZE, FRAME_DEPTH), color)
    }
    segments + listOfNotNull(plus)
}

internal fun scrollBar(scroll: Double, maxScroll: Double): SpriteElement? {
    if (maxScroll == 0.0) return null
    val track = WINDOW.h - 2 * SCROLL_BAR_MARGIN
    val height = track * WINDOW.h / (WINDOW.h + maxScroll)
    val top = WINDOW.y + SCROLL_BAR_MARGIN + scroll / maxScroll * (track - height)
    val at = Placement(SCROLL_BAR_X, top + height / 2, LINE_WIDTH / LAYOUT.aspect, height, FRAME_DEPTH)
    return SpriteElement("scroll_bar", lineArt(at), at)
}

/** The page shader measures from this how far a wall pulled the page in */
internal fun fitMarker() = LAYOUT.emoteElement(
    GuideAssets.marker, GuideAssets.MARKER_SCALE, GuideAssets.MARKER_X, MARKER_Y, anchorX = 0.5, anchorY = 0.5,
    depth = GuideAssets.MARKER_DISTANCE,
    id = "marker",
)
