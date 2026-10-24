package com.mineinabyss.features.locks.listeners

import com.destroystokyo.paper.MaterialTags
import com.mineinabyss.cartridge.event.ComparatorReadEvent
import com.mineinabyss.cartridge.event.HopperToggleEvent
import com.mineinabyss.components.locks.LockData
import com.mineinabyss.components.locks.LockToggle
import com.mineinabyss.components.locks.lockData
import com.mineinabyss.features.locks.LocksModule
import com.mineinabyss.features.locks.lock
import com.mineinabyss.features.locks.lockHolder
import com.mineinabyss.features.locks.togglesForType
import io.papermc.paper.event.entity.ItemTransportingEntityValidateTargetEvent
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.data.Directional
import org.bukkit.entity.ArmorStand
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockDispenseEvent
import org.bukkit.event.block.CrafterCraftEvent
import org.bukkit.event.inventory.InventoryMoveItemEvent
import org.bukkit.event.inventory.InventoryPickupItemEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.Inventory
import org.bukkit.util.BoundingBox

private val SELF_FIRING = setOf(InventoryType.DROPPER, InventoryType.DISPENSER, InventoryType.CRAFTER)

private val WORLD_CHANGING_ITEMS = setOf(
    Material.SHEARS, Material.GLASS_BOTTLE, Material.BONE_MEAL, Material.FLINT_AND_STEEL, Material.FIRE_CHARGE, Material.HONEYCOMB, Material.BRUSH,
)

class TransferListener(private val locks: LocksModule) : Listener {
    // Blocks that fire themselves push items out on redstone, item output only covers hoppers pulling from them
    @EventHandler(ignoreCancelled = true)
    fun InventoryMoveItemEvent.onMoveItem() {
        val firedByRedstone = initiator == source && source.type in SELF_FIRING
        val sourceToggle = if (firedByRedstone) LockToggle.REDSTONE else LockToggle.ITEM_OUTPUT
        val sourceBlocked = lockOf(source)?.isOn(sourceToggle) == false
        if (sourceBlocked || lockOf(destination)?.isOn(LockToggle.ITEM_INPUT) == false) isCancelled = true
    }

    // Copper golems take from copper chests and drop off into any other chest they target
    @EventHandler
    fun ItemTransportingEntityValidateTargetEvent.onGolemTarget() {
        if (!isAllowed) return

        val lock = block.lock ?: return
        val toggle = if (Tag.COPPER_CHESTS.isTagged(block.type)) LockToggle.ITEM_OUTPUT else LockToggle.ITEM_INPUT
        if (!lock.isOn(toggle)) isAllowed = false
    }

    // LOWEST so DeeperWorld, which hands items picked up by a hopper to its copy in a linked section, sees the cancel
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun InventoryPickupItemEvent.onPickupItem() {
        if (lockOf(inventory)?.isOn(LockToggle.ITEM_INPUT) == false) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun BlockDispenseEvent.onDispense() {
        if (blockedRedstone(block) || affectsLockedTarget()) isCancelled = true
    }

    // Dispensers use some items on the block or entity in front of them, like buckets washing away wire or shears harvesting a hive
    private fun BlockDispenseEvent.affectsLockedTarget(): Boolean {
        val target = (block.blockData as? Directional)?.facing?.let(block::getRelative) ?: return false
        val type = item.type

        if (type in WORLD_CHANGING_ITEMS || MaterialTags.BUCKETS.isTagged(type)) return locks.isProtectedFromWorld(target)
        if (type.equipmentSlot == EquipmentSlot.HAND) return false

        return target.world.getNearbyEntities(BoundingBox.of(target)) { it is ArmorStand && it.lockData != null }.isNotEmpty()
    }

    @EventHandler(ignoreCancelled = true)
    fun CrafterCraftEvent.onCraft() {
        if (blockedRedstone(block)) isCancelled = true
    }

    @EventHandler
    fun ComparatorReadEvent.onComparatorRead() {
        val lock = source?.let(::readableLock) ?: itemFrame?.lockData ?: return
        if (!lock.isOn(LockToggle.COMPARATOR)) signal = 0
    }

    // Only switching off is refused, so a hopper locked while powered still turns back on
    @EventHandler
    fun HopperToggleEvent.onHopperToggle() {
        if (!isEnabled && blockedRedstone(block)) isCancelled = true
    }

    private fun lockOf(inventory: Inventory): LockData? = inventory.lockHolder?.read()

    private fun blockedRedstone(block: Block): Boolean {
        if (!locks.lockables.isLockable(block)) return false

        val holder = block.lockHolder
        return LockToggle.REDSTONE in locks.lockables.togglesFor(holder) && holder.read()?.isOn(LockToggle.REDSTONE) == false
    }

    // The type check comes first, comparators read on every change to what they watch
    private fun readableLock(block: Block): LockData? {
        if (LockToggle.COMPARATOR !in togglesForType(block.type) || locks.lockables.isCustom(block)) return null

        return block.lock
    }
}
