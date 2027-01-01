package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideLayer
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.MobEntry
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.idofront.textcomponents.miniMsg
import kotlin.math.ceil
import net.kyori.adventure.text.Component

/** In rows, for a scroll that ends a hair beside one */
private const val ROUNDING = 1e-6

class MobGallery(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    private val config = content.bestiary

    fun build(ctx: OverlayBook.Screen, layer: GuideLayer?, creatures: List<Creature>): List<PlaneElement> {
        val area = l.bestiary.gallery.box
        if (layer == null) return column(area.x, area.y, area.w, body(config.undiscovered))

        val heading = pinned(layer.colored, l.top, s.heading)
        val shown = creatures
            .filter { layer.id in it.mob.layers && it.mob.hostility !in ctx.state.hiddenHostilities }
            .sortedWith(compareBy({ !it.hasEntry }, { !it.hasStats }, { it.mob.name }))
        if (shown.isEmpty()) return column(area.x, area.y, area.w, body(config.empty)) + heading

        val columns = l.bestiary.columns
        val w = (area.w - l.bestiary.columnGap * (columns - 1)) / columns
        val pitch = (area.h + l.bestiary.rowGap) / l.bestiary.rows
        val h = pitch - l.bestiary.rowGap
        val rows = shown.chunked(columns)
        val tiles = scrollRows(ctx.state, rows.size, pitch).flatMap { row ->
            rows[row].mapIndexed { i, creature ->
                val tile = Box(area.x + i * (w + l.bestiary.columnGap), area.y + row * pitch, w, h)
                MobTile(creature, tile, style, { tooltip(creature) }, { ctx.showDetails(creature.mob) }.takeIf { creature.hasEntry })
            }
        }
        return tiles.onEach { it.follow(ctx.state.scroll, area) } + heading + scrollbar(ctx.state, l.bestiary.scrollbar.box, layer.whistle?.let(Emotes::find))
    }

    /** What is below the book would show through the blur around it, so only the rows in view are built, and while it scrolls also the ones it leaves */
    private fun scrollRows(state: BookState, rows: Int, pitch: Double): IntRange {
        val fitting = l.bestiary.rows
        state.rowPitch = pitch
        state.limitScroll((rows - fitting) * pitch)

        val (from, to) = listOf(state.scroll.current, state.scroll.target).sorted()
        val first = (from / pitch + ROUNDING).toInt()
        val last = ceil(to / pitch - ROUNDING).toInt() + fitting - 1
        return first..last.coerceAtMost(rows - 1)
    }

    private fun OverlayBook.Screen.showDetails(mob: MobEntry) {
        state.galleryScroll = state.scroll.target
        navigate {
            selectedMob = mob.id
            mobTurn = START_TURN
        }
    }

    private fun tooltip(creature: Creature): List<Component> {
        val hints = config.hints
        val hint = when (creature.look) {
            MobLook.UNKNOWN -> hints.unseen
            MobLook.SEEN -> hints.nameless
            MobLook.KILLED -> config.unlocks.lore.kills?.let { goal -> hints.kills.replace("{done}", "${creature.kills}").replace("{total}", "$goal") }
            MobLook.COMPLETE -> hints.recorded
        }
        return listOfNotNull(if (creature.hasStats) creature.mob.name else config.unknown, hint).map { it.miniMsg() }
    }
}
