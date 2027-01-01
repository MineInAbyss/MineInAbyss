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
import com.mineinabyss.features.overlay.MenuModel
import com.mineinabyss.features.overlay.PlaneElement

class BestiaryPage(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    private val config = content.bestiary
    private val missingModels = mutableSetOf<String>()
    private val progress = BestiaryProgress(style, images, content)
    private val gallery = MobGallery(style, images, content)
    private val details = MobDetails(style, images, content)

    val page = OverlayPage(
        "bestiary",
        effect = { if (it.state.selectedMob == null) GuideAssets.gallery else null },
        selected = { it.selectedMob != null },
    ) { ctx ->
        val records = ctx.player.mobRecords
        val discovered = content.discovered(ctx.player)
        val layer = shownLayer(ctx, discovered)
        val creatures = config.mobs.mapNotNull { creatureOf(it, records[it.id]) }
        val selected = creatures.find { it.mob.id == ctx.state.selectedMob }
        buildList {
            addAll(chrome(ctx, Tab.BESTIARY))
            addAll(column(l.leftX, l.top, l.leftW, heading("$title${config.title}")))
            addAll(layerColumn(ctx, l.layerColumnW, layer?.id.orEmpty(), known = discovered) { ctx.selectLayer(it) })
            addAll(filterColumn(ctx))
            if (layer != null) addAll(progress.build(layer, records))
            if (selected != null) addAll(details.build(ctx, selected, discovered))
            else addAll(gallery.build(ctx, layer, creatures))
        }
    }

    private fun shownLayer(ctx: OverlayBook.Screen, discovered: Set<String>): GuideLayer? {
        val id = ctx.state.bestiaryLayer
            ?: ctx.player.location.layer?.id?.takeIf { it in discovered }
            ?: config.defaultLayer?.takeIf { it in discovered }
            ?: discovered.firstOrNull()
        return id?.let(content::layer)
    }

    private fun OverlayBook.Screen.selectLayer(id: String) = navigate {
        bestiaryLayer = id
        selectedMob = null
    }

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

    private fun creatureOf(mob: MobEntry, record: MobRecord?): Creature? {
        val id = mob.model.blueprint ?: mob.id
        val blueprint = MenuModel.blueprint(id)
        if (blueprint == null) {
            if (missingModels.add(id)) abyss.logger.w("The guidebook bestiary leaves out ${mob.id}, ModelEngine has no model named $id")
            return null
        }

        return Creature(mob, blueprint, config.unlocks, record)
    }
}
