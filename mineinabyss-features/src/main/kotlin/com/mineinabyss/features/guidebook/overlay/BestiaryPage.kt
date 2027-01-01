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
import com.mineinabyss.features.overlay.MenuModel
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.TextBlock
import com.mineinabyss.features.overlay.tooltipFor
import com.mineinabyss.geary.papermc.toGeary
import com.mineinabyss.geary.papermc.tracking.items.ItemTracking
import com.mineinabyss.geary.prefabs.PrefabKey
import com.mineinabyss.idofront.textcomponents.miniMsg
import org.bukkit.entity.Player

/** In degrees, 0 faces the viewer */
private const val START_TURN = -40f
private const val MODEL_TOP = 0.17
private const val MODEL_HEIGHT = 0.27
private const val TEXT_TOP = MODEL_TOP + MODEL_HEIGHT + 0.02

class BestiaryPage(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    private val config = content.bestiary
    private val unlocks = config.unlocks
    private val progress = BestiaryProgress(style, images, content)
    private val failedDrops = mutableSetOf<String>()

    val page = OverlayPage("bestiary", selected = { it.selectedMob != null }) { ctx ->
        val state = ctx.state
        val records = ctx.player.mobRecords
        val discovered = content.discovered(ctx.player)
        val selected = state.bestiaryLayer
            ?: ctx.player.location.layer?.id?.takeIf { it in discovered }
            ?: config.defaultLayer?.takeIf { it in discovered }
            ?: discovered.firstOrNull()
        val layer = selected?.let(content::layer)
        val pages = config.mobs
            .filter { selected in it.layers && it.hostility !in state.hiddenHostilities }
            .sortedWith(compareBy({ !unlocks.entry.isMet(records[it.id]) }, { !unlocks.stats.isMet(records[it.id]) }, { it.name }))
            .chunked(l.mobsPerPage)
        state.mobPage = state.mobPage.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
        fun selectLayer(id: String) = ctx.navigate {
            bestiaryLayer = id
            mobPage = 0
            selectedMob = null
        }
        chrome(ctx, Tab.BESTIARY) +
            column(l.leftX, l.top, l.leftW, heading("$title${config.title}")) +
            layerColumn(ctx, l.layerColumnW, selected.orEmpty(), known = discovered, onSelect = ::selectLayer) +
            filterColumn(ctx) +
            layer?.let { progress.bars(it, records) }.orEmpty() +
            (state.selectedMob?.let(content::mob)?.let { mobDetail(ctx, it, records[it.id], discovered) } ?: mobList(ctx, layer, pages, records))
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

    private fun mobList(ctx: OverlayBook.Screen, layer: GuideLayer?, pages: List<List<MobEntry>>, records: Map<String, MobRecord>): List<PlaneElement> {
        if (layer == null) return column(l.rightX, l.top, l.rightW, body(config.undiscovered))

        val entries = pages.getOrNull(ctx.state.mobPage).orEmpty()
            .map { mob ->
                val record = records[mob.id]
                if (!unlocks.entry.isMet(record)) return@map body("$muted${config.unknown}")

                val mark = if (unlocks.areMet(record)) " ${config.completion.mark}" else ""
                link("${nameOf(mob, record)}$mark") {
                    ctx.navigate {
                        selectedMob = mob.id
                        mobTurn = START_TURN
                    }
                }
            }
            .ifEmpty { listOf(body(config.empty)) }
        return column(l.rightX, l.top, l.rightW, listOf(heading(layer.colored)) + entries) + pager(ctx, pages.size) + progress.seal(layer, records)
    }

    private fun pager(ctx: OverlayBook.Screen, pages: Int): List<PlaneElement> {
        if (pages <= 1) return emptyList()
        val state = ctx.state
        val w = layout.textWidth(MinecraftFont.LINE_HEIGHT, s.subheading)
        val h = lineHeight(s.subheading)
        fun button(offset: Double, glyph: String, label: String, delta: Int) =
            OverlayElement(l.rightX + l.rightW - offset, 1 - l.pager.y, w, h, "$ink$glyph".miniMsg(), s.subheading, label = label) {
                state.mobPage = (state.mobPage + delta).coerceIn(0, pages - 1)
                ctx.refresh()
            }
        return listOf(
            button(l.pager.previousX, t.previousGlyph, t.previous, delta = -1),
            button(l.pager.nextX, t.nextGlyph, t.next, delta = 1),
        )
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
        val blueprint = MenuModel.blueprint(mob.model.blueprint ?: mob.id) ?: return null

        return MobModelElement(Box(l.rightX, MODEL_TOP, l.rightW, MODEL_HEIGHT), mob.model, blueprint, ctx.state.mobTurn, onClick = ctx::toggleGrab)
    }

    private fun dropName(key: String) = key.substringAfter(':').replace('_', ' ')

    private fun dropItem(player: Player, key: String) =
        runCatching { player.world.toGeary().getAddon(ItemTracking).createItem(PrefabKey.of(key)) }
            .onFailure { if (failedDrops.add(key)) abyss.logger.w("Guidebook drop $key failed to turn into an item: $it") }
            .getOrNull()
}
