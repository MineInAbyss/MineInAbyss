package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.components.guidebook.MobRecord
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideLayer
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.MobEntry
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.helpers.mobRecords
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.HOVER_GROWTH
import com.mineinabyss.features.overlay.MenuModel
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.PlaneLayout
import com.mineinabyss.features.overlay.SpriteElement
import com.mineinabyss.features.overlay.TextBlock
import com.mineinabyss.features.overlay.tooltipFor
import com.mineinabyss.geary.papermc.toGeary
import com.mineinabyss.geary.papermc.tracking.items.ItemTracking
import com.mineinabyss.geary.prefabs.PrefabKey
import com.mineinabyss.idofront.textcomponents.miniMsg
import com.ticxo.modelengine.api.generator.blueprint.ModelBlueprint
import kotlin.math.ceil
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Color
import org.bukkit.entity.Player

/** In degrees, 0 faces the viewer */
private const val START_TURN = -40f
private const val MODEL_TOP = 0.17
private const val MODEL_HEIGHT = 0.27
private const val TEXT_TOP = MODEL_TOP + MODEL_HEIGHT + 0.02

/** In rows, for a scroll that ends a hair beside one */
private const val ROUNDING = 1e-6
private const val MARK_DISTANCE = PlaneLayout.PLANE_DISTANCE - 0.02

class BestiaryPage(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    private val config = content.bestiary
    private val unlocks = config.unlocks
    private val progress = BestiaryProgress(style, images, content)
    private val failedDrops = mutableSetOf<String>()
    private val smudge = Color.fromRGB(TextColor.fromHexString(c.smudge)!!.value())
    private val missingModels = mutableSetOf<String>()

    val page = OverlayPage("bestiary", effect = { if (it.state.selectedMob == null) GuideAssets.gallery else null }, selected = { it.selectedMob != null }) { ctx ->
        val state = ctx.state
        val records = ctx.player.mobRecords
        val discovered = content.discovered(ctx.player)
        val selected = state.bestiaryLayer
            ?: ctx.player.location.layer?.id?.takeIf { it in discovered }
            ?: config.defaultLayer?.takeIf { it in discovered }
            ?: discovered.firstOrNull()
        val layer = selected?.let(content::layer)
        val mobs = config.mobs
            .filter { selected in it.layers && it.hostility !in state.hiddenHostilities }
            .sortedWith(compareBy({ !unlocks.entry.isMet(records[it.id]) }, { !unlocks.stats.isMet(records[it.id]) }, { it.name }))
        fun selectLayer(id: String) = ctx.navigate {
            bestiaryLayer = id
            selectedMob = null
        }
        chrome(ctx, Tab.BESTIARY) +
            column(l.leftX, l.top, l.leftW, heading("$title${config.title}")) +
            layerColumn(ctx, l.layerColumnW, selected.orEmpty(), known = discovered, onSelect = ::selectLayer) +
            filterColumn(ctx) +
            layer?.let { progress.bars(it, records) + progress.seal(it, records) }.orEmpty() +
            (state.selectedMob?.let(content::mob)?.let { mobDetail(ctx, it, records[it.id], discovered) } ?: gallery(ctx, layer, mobs, records))
    }

    private fun nameOf(mob: MobEntry, record: MobRecord?) = if (unlocks.stats.isMet(record)) mob.colored else "<${mob.color}>${config.unknown}"

    private fun filterColumn(ctx: OverlayBook.Screen): List<PlaneElement> {
        val hidden = ctx.state.hiddenHostilities
        val filters = config.hostilities.map { (id, name) ->
            val box = if (id in hidden) t.unchecked else t.checked
            small("$box $name") {
                if (!hidden.remove(id)) hidden.add(id)
                ctx.refresh()
            }
        }
        val x = l.leftX + l.layerColumnW + l.columnGap
        return column(x, l.top + l.headingGap, l.leftX + l.leftW - x, filters)
    }

    private fun gallery(ctx: OverlayBook.Screen, layer: GuideLayer?, mobs: List<MobEntry>, records: Map<String, MobRecord>): List<PlaneElement> {
        val area = l.bestiary.gallery.box
        if (layer == null) return column(area.x, area.y, area.w, body(config.undiscovered))

        val heading = pinned(layer.colored, l.top, s.heading)
        if (mobs.isEmpty()) return column(area.x, area.y, area.w, body(config.empty)) + heading

        val columns = l.bestiary.columns
        val w = (area.w - l.bestiary.columnGap * (columns - 1)) / columns
        val pitch = (area.h + l.bestiary.rowGap) / l.bestiary.rows
        val h = pitch - l.bestiary.rowGap
        val rows = mobs.mapNotNull { mob -> blueprintOf(mob)?.let { mob to it } }.chunked(columns)
        val shown = scrollRows(ctx.state, rows.size, pitch, area)
        val tiles = shown.flatMap { row ->
            rows[row].flatMapIndexed { i, (mob, blueprint) ->
                tile(ctx, mob, records[mob.id], blueprint, Box(area.x + i * (w + l.bestiary.columnGap), area.y + row * pitch, w, h))
            }
        }
        return tiles.onEach { it.follow(ctx.state.scroll, area) } + heading + scrollbar(ctx.state, l.bestiary.scrollbar.box, layer.whistle?.let(Emotes::find))
    }

    /** What is below the book would show through the blur around it, so only the rows in view are built, and while it scrolls also the ones it leaves */
    private fun scrollRows(state: BookState, rows: Int, pitch: Double, area: Box): IntRange {
        val fitting = l.bestiary.rows
        state.rowPitch = pitch
        state.maxScroll = ((rows - fitting) * pitch).coerceIn(0.0, GuideAssets.MAX_SCROLL)
        if (state.scroll.target > state.maxScroll) state.scroll.jumpTo(state.maxScroll)

        val (from, to) = listOf(state.scroll.current, state.scroll.target).sorted()
        val first = (from / pitch + ROUNDING).toInt()
        val last = ceil(to / pitch - ROUNDING).toInt() + fitting - 1
        return first..last.coerceAtMost(rows - 1)
    }

    private fun blueprintOf(mob: MobEntry): ModelBlueprint? {
        val id = mob.model.blueprint ?: mob.id
        return MenuModel.blueprint(id) ?: null.also { if (missingModels.add(id)) abyss.logger.w("The guidebook bestiary leaves out ${mob.id}, ModelEngine has no model named $id") }
    }

    private fun tile(ctx: OverlayBook.Screen, mob: MobEntry, record: MobRecord?, blueprint: ModelBlueprint, area: Box): List<PlaneElement> {
        val open = {
            ctx.state.galleryScroll = ctx.state.scroll.target
            ctx.navigate {
                selectedMob = mob.id
                mobTurn = START_TURN
            }
        }
        val seen = unlocks.entry.isMet(record)
        val look = when {
            !seen -> MobLook.UNKNOWN
            !unlocks.stats.isMet(record) -> MobLook.SEEN
            else -> MobLook.KILLED
        }
        val model = MobTile(mob, blueprint, area.stretched(TILE_MODEL_WIDTH, TILE_MODEL_HEIGHT), look, smudge.takeUnless { seen }, { tooltip(mob, record) }, open.takeIf { seen })
        return listOfNotNull(model, if (unlocks.areMet(record)) mark(mob, area) else null)
    }

    private fun mark(mob: MobEntry, tile: Box): PlaneElement {
        val emote = Emotes.get(GuideAssets.CHECKMARK)
        val h = l.bestiary.mark
        val w = h * Emotes.bounds(emote).textureWidth / emote.height / layout.aspect
        return SpriteElement("mark:${mob.id}", emote, Box(tile.x + tile.w - w, tile.y + tile.h - h, w, h).at(MARK_DISTANCE))
    }

    private fun tooltip(mob: MobEntry, record: MobRecord?): List<Component> {
        val hints = config.hints
        val goal = unlocks.lore.kills
        val hint = when {
            !unlocks.entry.isMet(record) -> hints.unseen
            !unlocks.stats.isMet(record) -> hints.nameless
            unlocks.lore.isMet(record) -> hints.recorded
            goal != null -> hints.kills.replace("{done}", "${record?.kills ?: 0}").replace("{total}", "$goal")
            else -> null
        }
        return listOfNotNull(if (unlocks.stats.isMet(record)) mob.name else config.unknown, hint).map { it.miniMsg() }
    }

    private fun mobDetail(ctx: OverlayBook.Screen, mob: MobEntry, record: MobRecord?, discovered: Set<String>): List<PlaneElement> {
        val located = mob.layers.joinToString(", ") { if (it in discovered) content.layer(it).colored else "$muted${content.layers.unknownLayer}$ink" }
        val blocks = buildList {
            add(small("$title${config.located} $ink$located"))
            addAll(statsOf(ctx, mob, record))
            add(body(if (unlocks.lore.isMet(record)) mob.behaviour else "$muted${config.unknown}"))
            addAll(buttons(ctx, mob.buttons))
        }
        val text = column(l.rightX, TEXT_TOP, l.rightW, blocks)
        return scrolled(ctx, column(l.rightX, l.top, l.rightW, heading(nameOf(mob, record))) + listOfNotNull(figure(ctx, mob)) + text)
    }

    private fun statsOf(ctx: OverlayBook.Screen, mob: MobEntry, record: MobRecord?): List<TextBlock> {
        if (!unlocks.stats.isMet(record)) return listOf(
            small("$title${config.danger} $muted${config.unknown}   ${config.healthIcon} ${config.unknown}"),
            small("$title${config.drops} $muted${config.unknown}"),
        )

        val stars = "<${c.danger}>${config.star.repeat(mob.danger)}<${c.starEmpty}>${config.star.repeat(config.maxDanger - mob.danger)}"
        val drops = mob.drops.mapIndexed { i, key ->
            val item = dropItem(ctx.player, key)
            if (item != null) TextBlock(emptyList(), s.body, item = item, tooltip = { item.tooltipFor(ctx.player) })
            else body(dropName(key) + if (i < mob.drops.lastIndex) "," else "")
        }
        return listOfNotNull(
            small("$title${config.danger} $stars   <${c.danger}>${config.healthIcon} $ink${mob.health}"),
            TextBlock(emptyList(), s.body, row = listOf(body("$title${config.drops}")) + drops).takeIf { drops.isNotEmpty() },
        )
    }

    private fun figure(ctx: OverlayBook.Screen, mob: MobEntry): PlaneElement? {
        val blueprint = blueprintOf(mob) ?: return null

        return MobFigure(Box(l.rightX, MODEL_TOP, l.rightW, MODEL_HEIGHT), mob.model, blueprint, ctx.state.mobTurn, onClick = ctx::toggleGrab)
    }

    private fun dropName(key: String) = key.substringAfter(':').replace('_', ' ')

    private fun dropItem(player: Player, key: String) =
        runCatching { player.world.toGeary().getAddon(ItemTracking).createItem(PrefabKey.of(key)) }
            .onFailure { if (failedDrops.add(key)) abyss.logger.w("Guidebook drop $key failed to turn into an item: $it") }
            .getOrNull()
}

/** Of the tile. A model is measured for a full turn, so from one side it is narrower than that */
private const val TILE_MODEL_WIDTH = 1.15
private const val TILE_MODEL_HEIGHT = 0.87

private const val SHARP_DEPTH = 2.2
private const val SHARP_REACH = 0.2

/** Halfway between [GuideAssets.BLURRED_FROM] and [GuideAssets.BEHIND_PAGE_FROM] */
private const val BLURRED_DEPTH = 2.78
private const val BLURRED_REACH = 0.34

private enum class MobLook(val depth: Double, val reach: Double) {
    UNKNOWN(BLURRED_DEPTH, BLURRED_REACH),
    SEEN(BLURRED_DEPTH, BLURRED_REACH),
    KILLED(SHARP_DEPTH, SHARP_REACH),
}

private class MobTile(
    mob: MobEntry,
    blueprint: ModelBlueprint,
    area: Box,
    look: MobLook,
    tint: Color?,
    override val tooltip: () -> List<Component>,
    override val onClick: (() -> Unit)?,
) : MobModelElement(area, mob.model, blueprint, START_TURN, look.depth, look.reach, tint) {
    override val key = "mob:${mob.id}:$look"

    override fun hover(on: Boolean) = grow(if (on && clickable) HOVER_GROWTH else 1f)
}

private fun Box.stretched(wide: Double, high: Double) = Box(x + w * (1 - wide) / 2, y + h * (1 - high) / 2, w * wide, h * high)
