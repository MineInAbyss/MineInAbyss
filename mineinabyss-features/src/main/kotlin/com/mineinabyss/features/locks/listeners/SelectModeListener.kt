package com.mineinabyss.features.locks.listeners

import com.mineinabyss.features.locks.LocksModule
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.entity.EntityPickupItemEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent

class SelectModeListener(private val locks: LocksModule) : Listener {
    private val selectMode = locks.selectMode

    @EventHandler(priority = EventPriority.LOW)
    fun PlayerInteractEvent.onLeftClick() {
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK) return
        if (selectMode.handleLeftClick(player)) isCancelled = true
    }

    // Hitting an entity is an attack rather than a left click interaction
    @EventHandler(priority = EventPriority.LOW)
    fun PrePlayerAttackEntityEvent.onAttackWhileSelecting() {
        if (selectMode.handleLeftClick(player)) isCancelled = true
    }

    // Creative players break blocks without a cancellable left click first
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun BlockBreakEvent.onBreakWhileSelecting() {
        if (selectMode.isSelecting(player) && locks.isHoldingLockItem(player)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerDropItemEvent.onDropLockItem() {
        if (locks.isLockItem(itemDrop.itemStack, player.world)) selectMode.refreshLater(player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun EntityPickupItemEvent.onPickupLockItem() {
        val player = entity as? Player ?: return
        if (locks.isLockItem(item.itemStack, player.world)) selectMode.refreshLater(player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun InventoryClickEvent.onMoveItems() {
        (whoClicked as? Player)?.let(selectMode::refreshLater)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun InventoryDragEvent.onDragItems() {
        (whoClicked as? Player)?.let(selectMode::refreshLater)
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() = selectMode.endSession(player)

    @EventHandler
    fun PlayerChangedWorldEvent.onChangeWorld() = selectMode.cancel(player)

    // The client drops the outlines of the selection when it respawns
    @EventHandler
    fun PlayerRespawnEvent.onRespawn() = selectMode.cancel(player)
}
