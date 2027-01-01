package com.mineinabyss.features.locks.listeners

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.cartridge.event.ChestConnectEvent
import com.mineinabyss.components.locks.LockData
import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.cachedPlayerName
import com.mineinabyss.features.locks.*
import com.mineinabyss.idofront.time.ticks
import kotlinx.coroutines.delay
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Waterlogged
import org.bukkit.block.data.type.Chest
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.*
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.entity.EntityExplodeEvent
import org.bukkit.event.entity.EntityInteractEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.PlayerBucketEmptyEvent
import org.bukkit.event.player.PlayerBucketFillEvent
import org.bukkit.event.player.PlayerInteractEvent

private val BLOCK_TOOLS = setOf(Material.FLINT_AND_STEEL, Material.FIRE_CHARGE, Material.HONEYCOMB, Material.BONE_MEAL, Material.BRUSH)

class ProtectionListener(private val locks: LocksModule) : Listener {
    private val lockedBreaks = mutableMapOf<BlockBreakEvent, LockData>()

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun PlayerInteractEvent.onUseLocked() {
        if (action != Action.RIGHT_CLICK_BLOCK && action != Action.PHYSICAL) return
        val holder = clickedBlock?.lockHolder ?: return

        if (action == Action.PHYSICAL) {
            if (locks.deniesUse(player, holder, notify = false)) isCancelled = true
            return
        }

        // Sneaking with an item in either hand skips the block's own use, like ServerPlayerGameMode.useItemOn.
        // Only tools that change the block themselves are held back then, like a shovel putting out a campfire, so players can still build against it
        val inventory = player.inventory
        val holdsItem = !(inventory.itemInMainHand.isEmpty && inventory.itemInOffHand.isEmpty)
        if (player.isSneaking && holdsItem) {
            val usesBlockTool = item?.let { isBlockTool(it.type) } == true
            if (usesBlockTool && locks.deniesUse(player, holder, notify = false)) setUseItemInHand(Event.Result.DENY)
            return
        }

        // Denying the block also keeps the item in hand from being used on it
        if (locks.deniesUse(player, holder)) setUseInteractedBlock(Event.Result.DENY)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun InventoryOpenEvent.onOpenLockedInventory() {
        if (inventory.type == InventoryType.LECTERN) return

        val player = player as? Player ?: return
        val holder = inventory.lockHolder ?: return
        if (locks.deniesUse(player, holder, notify = false)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun BlockBreakEvent.onBreakLocked() {
        if (locks.deniesBreak(player, block)) isCancelled = true
    }

    // CustomBlockData clears the lock of blocks without a tile entity at MONITOR, possibly before this listener after a reload.
    // So it is read here, and only acted on at MONITOR once no other plugin can cancel the break anymore.
    // Custom blocks are left to their own break event, which hands the lock item back
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun BlockBreakEvent.onBreakingLocked() {
        if (!locks.lockables.isCustom(block)) block.lock?.let { lockedBreaks[this] = it }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun BlockBreakEvent.onBrokeLocked() {
        val lock = lockedBreaks.remove(this) ?: return
        if (!isCancelled) locks.onLockedBlockRemoved(block, player, lock)
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun BlockPlaceEvent.onPlaceOverLockedMirror() {
        val placed = (this as? BlockMultiPlaceEvent)?.replacedBlockStates?.map { it.block } ?: listOf(block)
        if (placed.any { locks.deniesReplacingMirror(player, it) }) isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun BlockPlaceEvent.onBlockTableBookshelf() {
        if (Tag.ENCHANTMENT_POWER_TRANSMITTER.isTagged(block.type) || !block.shieldsLockedTable(player)) return

        isCancelled = true
        locks.messages.error(player, locks.messages.cutsOffLockedTable)
    }

    // Extending a locked machine could rewire it, so it takes the same rights as breaking part of it
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    fun BlockPlaceEvent.onAttachToLockedCircuit() {
        if (!locks.circuit.isPart(block)) return
        val blocking = locks.circuit.foreignNeighbour(block, player) ?: return

        isCancelled = true
        val owner = cachedPlayerName(blocking.owner) ?: locks.messages.unknownOwner
        locks.messages.error(player, locks.messages.connectsToLockedCircuit, unparsed("owner", owner))
    }

    // The event also fires for changes in place, like lighting a campfire or waxing a copper chest, which keep their lock
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun BlockPlaceEvent.onPlaceClearStale() {
        val replaced = (this as? BlockMultiPlaceEvent)?.replacedBlockStates ?: listOf(blockReplacedState)
        replaced.filterNot { it.type.sameBlockAs(it.block.type) }.map { it.block }.filter { LockStorage.readBlock(it) != null }.forEach {
            LockStorage.writeBlock(it, null)
            locks.padlocks.refreshBlock(it)
        }
    }

    // Arrows and mobs press buttons and plates through this event, players use the interact event above
    @EventHandler(ignoreCancelled = true)
    fun EntityInteractEvent.onEntityPress() {
        val holder = block.lockHolder
        val lock = holder.read() ?: return
        if (locks.lockables.isPublicUse(lock, holder)) return

        val shooter = (entity as? Projectile)?.shooter as? Player
        if (shooter == null || !shooter.canAccess(lock)) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun EntityExplodeEvent.onExplode() {
        blockList().removeIf(locks.protectedFromSyncedWorld(blockList()))
    }

    @EventHandler(ignoreCancelled = true)
    fun BlockExplodeEvent.onExplode() {
        blockList().removeIf(locks.protectedFromSyncedWorld(blockList()))
    }

    @EventHandler(ignoreCancelled = true)
    fun BlockPistonExtendEvent.onPistonExtend() {
        if (movesLocked(block, direction, blocks)) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun BlockPistonRetractEvent.onPistonRetract() {
        if (movesLocked(block, direction.oppositeFace, blocks)) isCancelled = true
    }

    // Fluids wash away wire and plates and put out campfires.
    // A dragon egg teleports through this event too, and unlike fluids it blocks enchanting power when it lands in a bookshelf's gap
    @EventHandler(ignoreCancelled = true)
    fun BlockFromToEvent.onFlowInto() {
        val locked = locks.lockables.isLockable(toBlock) && toBlock.isLocked
        val cutsOffTable = block.type == Material.DRAGON_EGG && toBlock.shieldsLockedTable(null)
        if (locked || cutsOffTable) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun PlayerBucketFillEvent.onFillFrom() {
        if (locks.deniesReplacingMirror(player, block)) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun PlayerBucketEmptyEvent.onEmptyInto() {
        if (locks.deniesReplacingMirror(player, block)) {
            isCancelled = true
            return
        }

        val holder = block.lockHolder
        val lock = holder.read() ?: return

        // Only a waterloggable block stays when liquid is poured into it, anything else is washed away
        val survives = block.blockData is Waterlogged && !locks.lockables.isPublicUse(lock, holder)
        val allowed = if (survives) player.canAccess(lock) else player.canBreak(lock)
        if (!allowed) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun BlockBurnEvent.onBurn() {
        if (locks.isProtectedFromWorld(block)) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun EntityChangeBlockEvent.onMobGrief() {
        if (entity !is Player && locks.protectedFromSyncedWorld(listOf(block))(block)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGH)
    fun ChestConnectEvent.onConnectToLocked() {
        if (!LockStorage.readBlock(partner).protectsFrom(player)) return

        isCancelled = true
        locks.messages.error(player, locks.messages.chestMerge)
    }

    // Placements only reach the world after their event, so the lock is copied over a tick later
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun BlockPlaceEvent.onPlaceChest() {
        if (block.blockData !is Chest) return

        val placed = block
        abyss.launch {
            delay(1.ticks)
            val lock = placed.linkedHalf()?.let(LockStorage::readBlock) ?: return@launch
            if (LockStorage.readBlock(placed) != null) return@launch

            LockStorage.writeBlock(placed, lock)
            locks.padlocks.refresh(placed.lockHolder)
        }
    }

    private fun isBlockTool(type: Material) =
        Tag.ITEMS_SHOVELS.isTagged(type) || Tag.ITEMS_AXES.isTagged(type) || Tag.ITEMS_HOES.isTagged(type) || type in BLOCK_TOOLS

    // The block list includes blocks the piston breaks, like wire in its way
    private fun movesLocked(piston: Block, direction: BlockFace, moved: List<Block>): Boolean {
        if (moved.any(locks.protectedFromWorld(moved))) return true

        val pushed = moved + piston
        val affected = pushed.map { it.getRelative(direction) } +
                pushed.filter { it.type == Material.HONEY_BLOCK }.map { it.getRelative(BlockFace.UP) }
        return touchesLockedArmorStand(affected)
    }
}
