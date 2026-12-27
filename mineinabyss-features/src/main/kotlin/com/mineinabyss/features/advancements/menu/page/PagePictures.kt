package com.mineinabyss.features.advancements.menu.page

import com.mineinabyss.features.advancements.progress.NodeState

fun PageLayout.sizeOf(frame: String) = nodeSize * if (frame == "milestone") 1.25 else 1.0

class PagePictures(
    private val layout: MenuLayout,
    private val key: String,
    private val glyphs: Glyphs,
    limit: Double? = null,
) {
    val page = layout.pages.getValue(key)
    val area = PageArea(page, limit)
    val nodes = page.nodes.filterValues { area.isShown(Point(it.x, it.y)) }

    private val pieces = LinePieces(page, area, ::frameOf)

    fun frameOf(id: String) = page.nodes[id]?.frame?.takeIf { it in FRAMES } ?: "base"

    fun centerOf(id: String) = nodes.getValue(id).let { area.toScreen(Point(it.x, it.y)) }

    fun background(): List<Picture> {
        val tiles = glyphs.tiles[key].orEmpty().takeIf { page.background != null }.orEmpty()
        val image = area.image
        if (tiles.isEmpty()) {
            val glyph = glyphs["panel"] ?: return emptyList()
            val center = Point(area.seen.x + area.seen.w / 2, area.seen.y + area.seen.h / 2)
            return listOf(
                Picture.upright(glyph, PageLayer.BACKGROUND, center, area.seen.w, area.seen.h).copy(scrolls = false)
            )
        }
        return tiles.mapNotNull { tile ->
            Picture(
                glyphs[tile.glyph] ?: return@mapNotNull null,
                PageLayer.BACKGROUND,
                Point(image.x + (tile.x + tile.w / 2) * image.w, image.y + (tile.y + tile.h / 2) * image.h),
                Point(tile.w * image.w, 0.0),
                Point(0.0, tile.h * image.h),
            )
        }
    }

    fun lines(shown: Set<String>, stateOf: (String) -> NodeState): List<Picture> {
        val visible = page.lines.filter { line ->
            page.sourcesOf(line.from).any { it in shown } && page.targetsOf(line.to).any { it in shown }
        }
        val lit = visible.filter { isOn(it, stateOf) }
        val faint = visible.filter { it.before == Before.FAINT && it !in lit }
        val result = mutableListOf<Picture?>()
        for (piece in pieces.build(faint)) result += LinePieces.pictureOf(piece, "faint", PageLayer.FAINT, glyphs)
        for (piece in pieces.build(lit)) {
            result += LinePieces.pictureOf(piece, "shadow", PageLayer.SHADOW, glyphs)
            result += LinePieces.pictureOf(piece, "top", PageLayer.LINE, glyphs)
        }
        for ((id, joint) in page.joints) {
            if (!page.isPlus(id)) continue
            val out = page.linesOutOf(id)
            val glyph = when {
                out.any { it in lit } -> glyphs["plus"]
                out.any { it in faint } -> glyphs["plus_faint"]
                else -> null
            } ?: continue
            val size = page.nodeSize * 0.5
            result += Picture.upright(glyph, PageLayer.FRAME, area.toScreen(Point(joint.x, joint.y)), size, size)
        }
        return result.filterNotNull()
    }

    private fun isOn(line: PageLine, stateOf: (String) -> NodeState, seen: Set<PageLine> = emptySet()): Boolean {
        if (line.follow != null && line.from in page.joints) {
            val into = page.linesInto(line.from).filter { it != line && it !in seen }
            fun on(other: PageLine) = isOn(other, stateOf, seen + line)
            return into.isNotEmpty() && if (line.follow == Match.ALL) into.all(::on) else into.any(::on)
        }
        if (line.rules.isEmpty()) return true
        fun meets(rule: LineRule) = rule.state.matches(stateOf(rule.advancement))
        return if (line.match == Match.ANY) line.rules.any(::meets) else line.rules.all(::meets)
    }

    fun node(id: String, state: NodeState, hovered: Boolean): Pair<Picture?, Picture?> {
        val frame = frameOf(id)
        val center = centerOf(id)
        val pop = if (hovered) HOVER_POP else 1.0
        val size = page.sizeOf(frame) * pop
        val iconSize = page.nodeSize * 0.56 * pop
        val look = when (state) {
            NodeState.LOCKED -> "locked"
            NodeState.IN_PROGRESS -> "faded"
            NodeState.COMPLETED -> "full"
        }
        val drawn = when (state) {
            NodeState.LOCKED -> "locked"
            NodeState.IN_PROGRESS -> "ready"
            NodeState.COMPLETED -> "completed"
        }
        return glyphs["frame_${frame}_$drawn"]?.let { Picture.upright(it, PageLayer.FRAME, center, size, size) } to
                page.nodes[id]?.item?.let { glyphs["item/$look/$it"] }
                    ?.let { Picture.upright(it, PageLayer.ICON, center, iconSize, iconSize) }
    }

    fun scrollBar(scroll: Double): Picture? {
        val glyph = glyphs["bar"]?.takeIf { area.maxScroll > 1 } ?: return null
        val seen = area.seen
        val height = seen.h * seen.h / area.openHeight
        val top = seen.y + scroll / area.maxScroll * (seen.h - height)
        return Picture.upright(glyph, PageLayer.FRONT, Point(seen.x + seen.w + 15, top + height / 2), 6.0, height, BAR)
            .copy(scrolls = false)
    }

    fun button(other: String, hovered: Boolean): List<Picture> {
        val center = buttonCenter(other)
        val color = darker(WHITE, if (other == key) 1.0 else if (hovered) 0.8 else 0.55)
        val icon = glyphs["icon_${layout.pages.getValue(other).icon}"] ?: glyphs["icon_progression"]
        return listOfNotNull(
            glyphs["button"]?.let { Picture.upright(it, PageLayer.FRONT, center, BUTTON_SIZE, BUTTON_SIZE, color) },
            icon?.let { Picture.upright(it, PageLayer.FRONT, center, 38.0, 38.0, color).copy(lift = 0.005) },
        ).map { it.copy(scrolls = false) }
    }

    fun buttonCenter(other: String): Point {
        val i = layout.pages.keys.indexOf(other)
        return Point(90.0, PageArea.SCREEN_HEIGHT / 2 + (i - (layout.pages.size - 1) / 2.0) * 84)
    }

    companion object {
        const val BUTTON_SIZE = 64.0
        private const val HOVER_POP = 1.15
        private val FRAMES = setOf("base", "tangent", "milestone")
        private const val WHITE = 0xFFFFFF
        private const val BAR = 0xF3F5EF

        private fun darker(color: Int, by: Double) = listOf(16, 8, 0).fold(0) { result, shift ->
            result or (Math.round((color shr shift and 255) * by).toInt() shl shift)
        }
    }
}
