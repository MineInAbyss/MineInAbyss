package com.mineinabyss.features.whistle

import io.papermc.paper.datacomponent.DataComponentTypes
import org.bukkit.block.data.type.DecoratedPot
import org.bukkit.block.data.type.Shelf
import org.bukkit.entity.Allay
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player
import org.bukkit.event.Event.Result
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.PlayerArmorStandManipulateEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.inventory.ItemStack

/** A whistle never leaves the inventory of whoever took it out */
class WhistleKeepingListener(private val whistles: WhistlesModule) : Listener {
    @EventHandler(ignoreCancelled = true)
    fun PlayerDropItemEvent.keepWhistle() {
        if (player.isWhistle(itemDrop.itemStack)) isCancelled = true
    }

    @EventHandler
    fun PlayerDeathEvent.keepWhistle() {
        val kept = drops.filter { player.isWhistle(it) }
        drops.removeAll(kept)
        itemsToKeep.addAll(kept)
    }

    @EventHandler(ignoreCancelled = true)
    fun InventoryClickEvent.keepWhistle() {
        val player = whoClicked as? Player ?: return
        val swapped = when (click) {
            ClickType.NUMBER_KEY -> player.inventory.getItem(hotbarButton)
            ClickType.SWAP_OFFHAND -> player.inventory.itemInOffHand
            else -> null
        }
        val current = currentItem
        val leaves = when {
            clickedInventory != player.inventory -> player.isWhistle(cursor) || player.isWhistle(swapped)
            click == ClickType.DROP || click == ClickType.CONTROL_DROP -> player.isWhistle(current)
            click.isShiftClick -> player.isWhistle(current) && view.topInventory.type != InventoryType.CRAFTING
            else -> cursor.isBundle && player.isWhistle(current) || current.isBundle && player.isWhistle(cursor)
        }
        if (leaves) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun InventoryDragEvent.keepWhistle() {
        val player = whoClicked as? Player ?: return
        if (player.isWhistle(oldCursor) && rawSlots.any { it < view.topInventory.size }) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun PlayerInteractEntityEvent.keepWhistle() {
        if (rightClicked !is ItemFrame && rightClicked !is Allay) return
        if (player.isWhistle(player.inventory.getItem(hand))) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun PlayerArmorStandManipulateEvent.keepWhistle() {
        if (player.isWhistle(playerItem)) isCancelled = true
    }

    @EventHandler
    fun PlayerInteractEvent.keepWhistle() {
        if (action != Action.RIGHT_CLICK_BLOCK) return
        val takesWhistle = when (val block = clickedBlock?.blockData) {
            // Powered shelves swap with the whole hotbar
            is Shelf if block.isPowered -> (0..8).any { player.isWhistle(player.inventory.getItem(it)) }
            is Shelf, is DecoratedPot -> player.isWhistle(item)
            else -> false
        }
        if (takesWhistle) setUseInteractedBlock(Result.DENY)
    }

    private fun Player.isWhistle(item: ItemStack?) = whistles.isWhistle(item, world)

    private val ItemStack?.isBundle get() = this?.hasData(DataComponentTypes.BUNDLE_CONTENTS) == true
}
