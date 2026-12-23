package com.mineinabyss.features.achievements.menu.page

import com.mineinabyss.features.achievements.menu.map.nodes.Node
import com.mineinabyss.features.achievements.menu.rig.Cursor
import com.mineinabyss.features.achievements.menu.ui.Box
import com.mineinabyss.features.achievements.progress.NodeState
import com.mineinabyss.features.achievements.progress.PlayerProgress
import org.bukkit.Input
import org.bukkit.entity.TextDisplay
import kotlin.math.abs
import kotlin.math.hypot

class PageMap(
    private val layout: MenuLayout,
    private val glyphs: Glyphs,
    start: String,
    private val nodes: Map<String, Node>,
    private val requiresOf: (String) -> List<String>,
    newDisplay: () -> TextDisplay,
) {
    private val sprites = PageSprites(glyphs, newDisplay)
    private var key = start
    private var reveal = PageReveal(emptySet(), null)
    private var pictures = open(start)
    private var background = pictures.background()
    private var lines = emptyList<Picture>()
    private var linesFor: Map<String, NodeState>? = null

    private var scroll = 0.0
    private var scrollTarget = 0.0
    private var hoveredButton: String? = null

    var hovered: Node? = null
        private set

    private fun open(key: String, limit: Double? = null) = PagePictures(layout, key, glyphs, limit)

    fun boxOf(node: Node): Box {
        val center = pictures.centerOf(node.id)
        val size = pictures.page.sizeOf(pictures.frameOf(node.id)) * Picture.BLOCKS_PER_PIXEL
        val x = (center.x - PageArea.SCREEN_WIDTH / 2) * Picture.BLOCKS_PER_PIXEL
        val y = (PageArea.SCREEN_HEIGHT / 2 - center.y + scroll) * Picture.BLOCKS_PER_PIXEL
        return Box(x, y - size / 2, size, size)
    }

    fun scroll(notches: Int) = scrollBy(-notches * NOTCH)

    private fun scrollBy(pixels: Double) {
        scrollTarget = (scrollTarget + pixels).coerceIn(0.0, pictures.area.maxScroll)
    }

    fun click(): Boolean {
        val button = hoveredButton ?: return false
        if (button == key) return true
        key = button
        reveal = PageReveal(emptySet(), null)
        pictures = open(button)
        background = pictures.background()
        linesFor = null
        scroll = 0.0
        scrollTarget = 0.0
        return true
    }

    fun update(cursor: Cursor, input: Input?, progress: PlayerProgress) {
        if (input != null) {
            if (input.isForward) scrollBy(-KEY_SPEED)
            if (input.isBackward) scrollBy(KEY_SPEED)
        }
        val states = statesOf(progress)
        if (states != linesFor) {
            linesFor = states
            show(states)
        }
        scroll = if (abs(scrollTarget - scroll) < 0.5) scrollTarget else scroll + (scrollTarget - scroll) * 0.45
        hover(cursor)

        val all = LinkedHashMap<Any, Picture>()
        background.associateByTo(all) { it }
        lines.associateByTo(all) { it }
        for (id in visibleNodes) {
            val (frame, icon) = pictures.node(id, states.getValue(id), id == hovered?.id)
            frame?.let { all["frame" to id] = it }
            icon?.let { all["icon" to id] = it }
        }
        for (page in layout.pages.keys) {
            pictures.button(page, page == hoveredButton).forEachIndexed { i, picture -> all[Triple("button", page, i)] = picture }
        }
        pictures.scrollBar(scroll)?.let { all["bar"] = it }
        sprites.show(all, pictures.area, scroll)
    }

    private val visibleNodes get() = pictures.nodes.keys.filter { it in reveal.shown }

    private fun statesOf(progress: PlayerProgress): Map<String, NodeState> {
        val page = pictures.page
        val ids = page.nodes.keys + page.lines.flatMap { line -> line.rules.map { it.achievement } } +
                PageReveal.retroTagged(page).flatMap(requiresOf)
        return ids.associateWith(progress::stateOf)
    }

    private fun show(states: Map<String, NodeState>) {
        val limit = reveal.limit
        reveal = PageReveal.of(pictures.page, requiresOf, states::getValue)
        if (reveal.limit != limit) {
            pictures = open(key, reveal.limit)
            background = pictures.background()
            scrollBy(0.0)
            scroll = scroll.coerceAtMost(pictures.area.maxScroll)
        }
        lines = pictures.lines(reveal.shown, states::getValue)
    }

    private fun hover(cursor: Cursor) {
        hovered = null
        hoveredButton = null
        val x = PageArea.SCREEN_WIDTH / 2 + cursor.x / Picture.BLOCKS_PER_PIXEL
        val y = PageArea.SCREEN_HEIGHT / 2 - cursor.y / Picture.BLOCKS_PER_PIXEL
        hoveredButton = layout.pages.keys.find {
            val center = pictures.buttonCenter(it)
            hypot(center.x - x, center.y - y) <= PagePictures.BUTTON_SIZE / 2
        }
        val seen = pictures.area.seen
        if (y !in seen.y..seen.y + seen.h) return
        val id = visibleNodes.find {
            val center = pictures.centerOf(it)
            hypot(center.x - x, center.y - scroll - y) <= pictures.page.sizeOf(pictures.frameOf(it)) / 2
        }
        hovered = id?.let { nodes[it] }
    }

    fun remove() = sprites.remove()

    private companion object {
        const val NOTCH = 110.0
        const val KEY_SPEED = 22.0
    }
}
