package com.mineinabyss.features.whistle

import com.mineinabyss.components.whistle.PlayerWhistle
import com.mineinabyss.components.whistle.Whistle
import com.mineinabyss.features.helpers.loaded
import com.mineinabyss.features.menubuttons.MenuButtons
import com.mineinabyss.features.menubuttons.MenuButtonsFeature
import com.mineinabyss.geary.papermc.datastore.decodePrefabs
import com.mineinabyss.geary.papermc.toGeary
import com.mineinabyss.geary.papermc.tracking.entities.toGeary
import com.mineinabyss.geary.papermc.tracking.items.ItemTracking
import com.mineinabyss.geary.prefabs.PrefabKey
import com.mineinabyss.geary.serialization.setPersisting
import com.mineinabyss.idofront.messaging.error
import com.mineinabyss.idofront.textcomponents.miniMsg
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import org.bukkit.MusicInstrument
import org.bukkit.World
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import kotlin.time.DurationUnit

class WhistlesModule(val config: WhistlesConfig) {
    private val instruments = config.ranks.mapValues { (_, settings) -> settings.instrument() }

    fun isWhistle(item: ItemStack?, world: World): Boolean = whistlePrefab(item, world) != null

    fun showRank(item: ItemStack, player: Player) {
        val rank = when (config.whiteItem) {
            whistlePrefab(item, player.world) -> Whistle.WHITE
            else -> player.delverWhistle
        }
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFlags(Whistle.entries.map { it == rank }))
        item.setData(DataComponentTypes.ITEM_NAME, rank.displayName)

        val instrument = instruments[rank] ?: return item.unsetData(DataComponentTypes.INSTRUMENT)
        item.setData(DataComponentTypes.INSTRUMENT, instrument)
    }

    /** What the inventory slot shows, taking it out gives the same whistle */
    fun slotItem(player: Player): ItemStack? {
        val other = when {
            player.whistle != Whistle.WHITE -> Component.text("???")
            player.usesWhiteWhistle -> player.delverWhistle.displayName
            else -> Whistle.WHITE.displayName
        }
        return create(player)?.apply { lore(config.lore.map { it.miniMsg(Placeholder.component("other", other)) }) }
    }

    fun swap(player: Player) {
        val whistle = player.toGeary().get<PlayerWhistle>()?.takeIf { it.rank == Whistle.WHITE } ?: return
        player.toGeary().setPersisting(whistle.copy(usesDelverWhistle = !whistle.usesDelverWhistle))
        refresh(player)
    }

    fun takeOrPutBack(player: Player) {
        if (replaceCarried(player, null)) return

        val inventory = player.inventory
        val slot = inventory.heldItemSlot.takeIf { inventory.itemInMainHand.isEmpty } ?: inventory.firstEmpty()
        if (slot == -1) return player.error("You have no room for your whistle")

        inventory.setItem(slot, create(player))
    }

    /** Makes a carried whistle the same as the one in the inventory slot */
    fun refresh(player: Player) {
        create(player)?.let { replaceCarried(player, it) }
        loaded<MenuButtons>(MenuButtonsFeature)?.resend(player)
    }

    private fun replaceCarried(player: Player, replacement: ItemStack?): Boolean {
        val inventory = player.inventory
        val slots = inventory.contents.indices.filter { isWhistle(inventory.getItem(it), player.world) }
        slots.forEach { inventory.setItem(it, replacement) }

        val onCursor = isWhistle(player.itemOnCursor, player.world)
        if (onCursor) player.setItemOnCursor(replacement)

        return onCursor || slots.isNotEmpty()
    }

    private fun create(player: Player): ItemStack? =
        player.world.toGeary().getAddon(ItemTracking).createItem(player.slotPrefab)?.also { showRank(it, player) }

    private fun whistlePrefab(item: ItemStack?, world: World): PrefabKey? {
        if (item == null || item.isEmpty) return null
        return with(world.toGeary()) { item.persistentDataContainer.decodePrefabs() }.firstOrNull { it == config.item || it == config.whiteItem }
    }

    private val Player.delverWhistle get() = (whistle ?: Whistle.BELL).coerceAtMost(Whistle.BLACK)

    private val Player.usesWhiteWhistle get() = toGeary().get<PlayerWhistle>()?.let { it.rank == Whistle.WHITE && !it.usesDelverWhistle } == true

    private val Player.slotPrefab get() = if (usesWhiteWhistle) config.whiteItem else config.item

    private val Whistle.displayName get() = (config.ranks[this]?.name ?: id).miniMsg()

    private fun WhistleSettings.instrument() = MusicInstrument.create { factory ->
        factory.empty()
            .description(name.miniMsg())
            .soundEvent { it.empty().location(sound) }
            .range(range)
            .duration(cooldown.toDouble(DurationUnit.SECONDS).toFloat())
    }
}
