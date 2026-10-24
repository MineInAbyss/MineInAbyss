package com.mineinabyss.features.locks.nexo

import com.mineinabyss.components.locks.lockData
import com.mineinabyss.features.locks.LocksModule
import com.mineinabyss.features.locks.lockHolder
import com.mineinabyss.features.locks.protectsFrom
import com.nexomc.nexo.api.NexoFurniture
import com.nexomc.nexo.api.events.custom_block.NexoBlockBreakEvent
import com.nexomc.nexo.api.events.custom_block.NexoBlockInteractEvent
import com.nexomc.nexo.api.events.furniture.NexoFurnitureBreakEvent
import com.nexomc.nexo.api.events.furniture.NexoFurnitureDamageEvent
import com.nexomc.nexo.api.events.furniture.NexoFurnitureInteractEvent
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.inventory.EquipmentSlot

class NexoLockListener(private val locks: LocksModule) : Listener {

    // LOW runs before Nexo's click actions at HIGH and its storage at HIGHEST
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    fun NexoBlockInteractEvent.onUseLockedCustomBlock() {
        if (locks.deniesUse(player, block.lockHolder)) isCancelled = true
    }

    // HIGH runs after Nexo's own protection check, which cancels the event where the player may not interact
    @EventHandler(priority = EventPriority.HIGH)
    fun NexoBlockInteractEvent.onUseLockItemOnCustomBlock() {
        if (!locks.lockables.isLockable(block)) return
        if (locks.useLockItem(player, itemInHand, hand, isCancelled, block.lockHolder)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun NexoBlockBreakEvent.onBreakCustomBlock() {
        if (locks.deniesBreak(player, block)) isCancelled = true
    }

    // Nexo turns the block to air right after this event, before vanilla break listeners at the same priority see it
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun NexoBlockBreakEvent.onBrokeCustomBlock() = locks.onLockedBlockRemoved(block, player)

    // LOWEST runs before Nexo's jukebox at LOW and its doors at HIGH.
    // A click on a barrier hitbox arrives once per hand, so only the main hand is told
    @EventHandler(priority = EventPriority.LOWEST)
    fun NexoFurnitureInteractEvent.onUseLockedFurniture() {
        if (useFurniture == Event.Result.DENY) return
        if (locks.deniesUse(player, baseEntity.lockHolder, notify = hand == EquipmentSlot.HAND)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun NexoFurnitureInteractEvent.onUseLockItemOnFurniture() {
        if (!locks.lockables.isLockable(baseEntity)) return

        val denied = useFurniture == Event.Result.DENY
        if (locks.useLockItem(player, itemInHand, hand, denied, baseEntity.lockHolder)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun NexoFurnitureDamageEvent.onDamageFurniture() {
        if (baseEntity.lockData.protectsFrom(player)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun NexoFurnitureBreakEvent.onBreakFurniture() {
        if (locks.deniesBreak(player, baseEntity)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun NexoFurnitureBreakEvent.onBrokeFurniture() = locks.onLockedEntityRemoved(baseEntity, player)

    // Nexo breaks furniture through a break event on the air block it stands in, before any furniture event
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun BlockBreakEvent.onHitFurnitureWhileSelecting() {
        if (!block.type.isAir || !NexoFurniture.isFurniture(block.location)) return
        if (locks.selectMode.handleLeftClick(player)) isCancelled = true
    }
}
