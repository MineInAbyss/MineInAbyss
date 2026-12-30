package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideLayer
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.MobEntry
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.HoverArea
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.TextBlock
import com.mineinabyss.features.overlay.tooltipFor
import com.mineinabyss.geary.papermc.toGeary
import com.mineinabyss.geary.papermc.tracking.items.ItemTracking
import com.mineinabyss.geary.prefabs.PrefabKey
import com.mineinabyss.idofront.textcomponents.miniMsg
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

class BestiaryPage(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    private val failedDrops = mutableSetOf<String>()

    val page = OverlayPage("bestiary", effect = ::bestiaryEffect, selected = { it.selectedMob != null }) { ctx ->
        val state = ctx.state
        val selected = state.bestiaryLayer
            ?: ctx.player.location.layer?.id?.takeIf { id -> content.layers.layers.any { it.id == id } }
            ?: content.bestiary.defaultLayer
            ?: content.layers.layers.firstOrNull()?.id
            ?: ""
        val pages = content.bestiary.mobs
            .filter { selected in it.layers && it.hostility !in state.hiddenHostilities }
            .chunked(l.mobsPerPage)
        state.mobPage = state.mobPage.coerceIn(0, pages.lastIndex.coerceAtLeast(0))
        fun selectLayer(id: String) = ctx.navigate {
            bestiaryLayer = id
            mobPage = 0
            selectedMob = null
        }
        val right = state.selectedMob?.let(content::mob)?.let { mobDetail(ctx, it) } ?: mobList(ctx, content.layer(selected), pages)
        chrome(ctx, Tab.BESTIARY) +
            column(l.leftX, l.top, l.leftW, heading("$title${content.bestiary.title}")) +
            layerColumn(ctx, l.layerColumnW, selected, onSelect = ::selectLayer) +
            filterColumn(ctx) +
            right
    }

    private fun filterColumn(ctx: OverlayBook.Screen): List<PlaneElement> {
        val hidden = ctx.state.hiddenHostilities
        val filters = content.bestiary.hostilities.map { (id, name) ->
            val box = if (id in hidden) t.unchecked else t.checked
            small("$box $name") {
                if (!hidden.remove(id)) hidden.add(id)
                ctx.refresh()
            }
        }
        val x = l.leftX + l.layerColumnW + l.columnGap
        return column(x, l.top + l.headingGap, l.leftX + l.leftW - x, filters)
    }

    private fun mobList(ctx: OverlayBook.Screen, layer: GuideLayer, pages: List<List<MobEntry>>): List<PlaneElement> {
        val entries = pages.getOrNull(ctx.state.mobPage).orEmpty()
            .map { mob -> link(mob.colored) { ctx.navigate { selectedMob = mob.id } } }
            .ifEmpty { listOf(body(content.bestiary.empty)) }
        return column(l.rightX, l.top, l.rightW, listOf(heading(layer.colored)) + entries) + pager(ctx, pages.size)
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

    private fun mobDetail(ctx: OverlayBook.Screen, mob: MobEntry): List<PlaneElement> {
        if (mob.card != null) return cardDrops(ctx, mob)
        val b = content.bestiary
        val located = mob.layers.joinToString(", ") { content.layer(it).colored }
        val stars = "<${c.danger}>${b.star.repeat(mob.danger)}<${c.starEmpty}>${b.star.repeat(b.maxDanger - mob.danger)}"
        val drops = mob.drops.mapIndexed { i, key ->
            val item = dropItem(ctx.player, key)
            if (item != null) TextBlock(emptyList(), s.body, item = item, tooltip = { item.tooltipFor(ctx.player) })
            else body(dropName(key) + if (i < mob.drops.lastIndex) "," else "")
        }
        val blocks = listOf(
            heading(mob.colored),
            small("$title${b.located} $ink$located"),
            small("$title${b.danger} $stars   <${c.danger}>${b.healthIcon} $ink${mob.health}"),
            TextBlock(emptyList(), s.body, row = listOf(body("$title${b.drops}")) + drops),
            body(mob.behaviour),
        ) + buttons(ctx, mob.buttons)
        return scrolled(ctx, column(l.rightX, belowImage(mob.image), l.rightW, blocks))
    }

    private fun cardDrops(ctx: OverlayBook.Screen, mob: MobEntry) = mob.drops.mapIndexed { i, key ->
        val slot = l.card.dropSlot
        HoverArea("drop:$key", Box(slot.x + i * slot.w, slot.y, slot.w, slot.h)) { dropTooltip(ctx.player, key) }
    }

    private fun dropName(key: String) = key.substringAfter(':').replace('_', ' ')

    private fun dropTooltip(player: Player, key: String) =
        dropItem(player, key)?.tooltipFor(player) ?: listOf(Component.text(dropName(key).replaceFirstChar(Char::uppercase)))

    private fun dropItem(player: Player, key: String) =
        runCatching { player.world.toGeary().getAddon(ItemTracking).createItem(PrefabKey.of(key)) }
            .onFailure { if (failedDrops.add(key)) abyss.logger.w("Guidebook drop $key failed to turn into an item: $it") }
            .getOrNull()

    private fun bestiaryEffect(ctx: OverlayBook.Screen): Key? = ctx.state.selectedMob?.let(content::mob)?.run { card ?: image }?.let(GuideAssets::effect)
}
