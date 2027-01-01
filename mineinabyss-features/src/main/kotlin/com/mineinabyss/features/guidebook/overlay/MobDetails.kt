package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.MobEntry
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.TextBlock
import com.mineinabyss.features.overlay.tooltipFor
import com.mineinabyss.geary.papermc.toGeary
import com.mineinabyss.geary.papermc.tracking.items.ItemTracking
import com.mineinabyss.geary.prefabs.PrefabKey
import org.bukkit.entity.Player

private const val MODEL_TOP = 0.17
private const val MODEL_HEIGHT = 0.27
private const val TEXT_TOP = MODEL_TOP + MODEL_HEIGHT + 0.02

class MobDetails(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    private val config = content.bestiary
    private val failedDrops = mutableSetOf<String>()

    fun build(ctx: OverlayBook.Screen, creature: Creature, discovered: Set<String>): List<PlaneElement> {
        val mob = creature.mob
        val name = if (creature.hasStats) mob.colored else "<${mob.color}>${config.unknown}"
        val located = mob.layers.joinToString(", ") { if (it in discovered) content.layer(it).colored else "$muted${content.layers.unknownLayer}$ink" }
        val blocks = buildList {
            add(small("$title${config.located} $ink$located"))
            addAll(if (creature.hasStats) stats(ctx.player, mob) else unknownStats())
            add(body(if (creature.hasLore) mob.behaviour else "$muted${config.unknown}"))
            addAll(buttons(ctx, mob.buttons))
        }
        val figure = MobFigure(Box(l.rightX, MODEL_TOP, l.rightW, MODEL_HEIGHT), creature, ctx.state.mobTurn, onClick = ctx::toggleGrab)
        return scrolled(ctx, column(l.rightX, l.top, l.rightW, heading(name)) + figure + column(l.rightX, TEXT_TOP, l.rightW, blocks))
    }

    private fun unknownStats() = listOf(
        small("$title${config.danger} $muted${config.unknown}   ${config.healthIcon} ${config.unknown}"),
        small("$title${config.drops} $muted${config.unknown}"),
    )

    private fun stats(player: Player, mob: MobEntry): List<TextBlock> {
        val stars = "<${c.danger}>${config.star.repeat(mob.danger)}<${c.starEmpty}>${config.star.repeat(config.maxDanger - mob.danger)}"
        val danger = small("$title${config.danger} $stars   <${c.danger}>${config.healthIcon} $ink${mob.health}")
        if (mob.drops.isEmpty()) return listOf(danger)

        val drops = mob.drops.mapIndexed { i, key ->
            val item = dropItem(player, key)
            if (item != null) TextBlock(emptyList(), s.body, item = item, tooltip = { item.tooltipFor(player) })
            else body(dropName(key) + if (i < mob.drops.lastIndex) "," else "")
        }
        return listOf(danger, TextBlock(emptyList(), s.body, row = listOf(body("$title${config.drops}")) + drops))
    }

    private fun dropName(key: String) = key.substringAfter(':').replace('_', ' ')

    private fun dropItem(player: Player, key: String) =
        runCatching { player.world.toGeary().getAddon(ItemTracking).createItem(PrefabKey.of(key)) }
            .onFailure { if (failedDrops.add(key)) abyss.logger.w("Guidebook drop $key failed to turn into an item: $it") }
            .getOrNull()
}
