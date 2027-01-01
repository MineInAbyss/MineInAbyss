package com.mineinabyss.features.locks.display

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.components.locks.LockData
import com.mineinabyss.components.locks.lockData
import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.features.locks.*
import com.mineinabyss.idofront.time.ticks
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import kotlinx.coroutines.delay
import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import java.util.*
import net.minecraft.world.item.ItemStack as NmsItemStack

/** Everything here runs on the main thread */
class PadlockDisplays(private val locks: LocksModule) {
    private val viewers = mutableMapOf<UUID, PadlockViewer>()
    private val index = LockedChunkIndex(locks)
    private val overlay = PadlockOverlay(locks)

    private val pendingBlocks = mutableSetOf<BlockKey>()
    private val pendingEntities = mutableSetOf<UUID>()
    private var flushScheduled = false

    // Tasks queued before the feature closed must not send padlocks nothing would take back
    private var closed = false

    private val cachedItems = mutableMapOf<List<Boolean>, NmsItemStack>()

    fun refresh(holder: LockHolder) {
        when (holder) {
            is BlockLockHolder -> holder.blocks.flatMap { listOfNotNull(it, LockStorage.mirrorOf(it)) }.mapTo(pendingBlocks, ::BlockKey)
            is EntityLockHolder -> pendingEntities += holder.entity.uniqueId
        }

        scheduleFlush()
    }

    /** Drops the padlock of [block] once it is gone, even when something else already cleared its lock data */
    fun refreshBlock(block: Block) {
        pendingBlocks += BlockKey(block)
        scheduleFlush()
    }

    /** Blocks beside a padlock can move it, and the block a locked one hangs on takes it along when it goes */
    fun onNeighbourChanged(block: Block) {
        ALL_FACES.map(block::getRelative)
            .filter { it.isChunkLoaded() && locks.lockables.isLockable(it) }
            .map { it.lockHolder }
            .filter { it.read() != null }
            .forEach(::refresh)
    }

    fun onBlockChanged(block: Block) {
        if (locks.lockables.isLockable(block) && block.isLocked) refreshBlock(block)
        onNeighbourChanged(block)
    }

    fun onChunkSent(player: Player, chunk: Chunk) {
        val viewer = viewerFor(player, chunk.world)
        index.lockedIn(chunk).forEach { show(viewer, it) }
    }

    fun onChunkForgotten(player: Player, chunk: Chunk) {
        val viewer = viewers[player.uniqueId]?.takeIf { it.worldId == chunk.world.uid } ?: return
        val keys = viewer.byChunk.remove(chunk.chunkKey) ?: return
        viewer.hide(keys.toList())
    }

    fun onChunkUnloaded(chunk: Chunk) = index.invalidate(chunk.world.uid, chunk.chunkKey)

    fun onWorldUnloaded(world: World) = index.onWorldUnloaded(world)

    /** Waits a tick, so the vehicle exists on the client before anything is mounted on it */
    fun onEntityTrackStarted(player: Player, entity: Entity) {
        if (!locks.lockables.isLockable(entity)) return

        abyss.launch {
            delay(1.ticks)
            onEntityTracked(player, entity)
        }
    }

    private fun onEntityTracked(player: Player, entity: Entity) {
        if (closed || !player.isOnline || !entity.isValid || !locks.lockables.isLockable(entity)) return
        if (player in entity.trackedBy) showEntity(player, entity)
    }

    fun onEntityUntracked(player: Player, entity: Entity) {
        viewers[player.uniqueId]?.hide(listOf(EntityKey(entity.uniqueId)))
    }

    fun forget(player: Player) {
        viewers.remove(player.uniqueId)
    }

    fun showAll(player: Player) {
        if (closed) return

        player.sentChunks.forEach { onChunkSent(player, it) }
        player.world.entities.forEach { onEntityTracked(player, it) }
    }

    fun refreshViewer(player: Player) {
        if (closed) return

        val old = viewers[player.uniqueId] ?: return
        old.removeAll()
        viewers[player.uniqueId] = PadlockViewer(player, old.worldId, old.holdingLock)
        showAll(player)
    }

    fun refreshAllViewers() = viewers.values.toList().forEach { refreshViewer(it.player) }

    fun close() {
        closed = true
        viewers.values.forEach(PadlockViewer::removeAll)
        viewers.clear()
        index.clear()
    }

    fun onSneak(player: Player, isSneaking: Boolean) {
        viewers[player.uniqueId]?.let { tick(it, isSneaking) }
    }

    fun tick() = viewers.values.forEach { tick(it, it.player.isSneaking) }

    private fun tick(viewer: PadlockViewer, sneaking: Boolean) {
        val player = viewer.player
        if (!player.isOnline) return

        val holding = locks.isHoldingLockItem(player) || locks.isLockItem(player.inventory.itemInOffHand, player.world)
        if (holding != viewer.holdingLock) {
            viewer.holdingLock = holding
            ClientEntities.send(player, viewer.padlocks.values.map { PadlockPackets.item(player.world, it.id, lockItem(viewer, it.accessible)) })
        }

        overlay.update(viewer, sneaking)
    }

    fun onHitboxClick(player: Player, entityId: Int, attack: Boolean, hand: EquipmentSlot) {
        viewers[player.uniqueId]?.let { overlay.onHitboxClick(it, entityId, attack, hand) }
    }

    private fun scheduleFlush() {
        if (flushScheduled || closed) return

        flushScheduled = true
        // Changes are reported inside events, before a broken block or a split double chest has settled
        abyss.launch {
            delay(1.ticks)
            flush()
        }
    }

    private fun flush() {
        flushScheduled = false
        if (closed) return

        val blocks = pendingBlocks.toList().also { pendingBlocks.clear() }
        val entities = pendingEntities.map(::EntityKey).also { pendingEntities.clear() }

        blocks.forEach { it.block()?.let(LockStorage::clearIfGone) }
        blocks.groupBy { it.worldId to it.chunkKey }.forEach { (chunk, changed) -> updateChunk(chunk.first, chunk.second, changed) }

        viewers.values.forEach { it.hide(entities) }
        entities.mapNotNull { it.entity() }.forEach { entity ->
            entity.trackedBy.forEach { showEntity(it, entity) }
        }
    }

    private fun updateChunk(worldId: UUID, chunkKey: Long, changed: List<BlockKey>) {
        val world = Bukkit.getWorld(worldId)
            ?.takeIf { it.isChunkLoaded(chunkKey.toInt(), (chunkKey shr 32).toInt()) }
            ?: return index.invalidate(worldId, chunkKey)

        val chunk = world.getChunkAt(chunkKey)
        val update = index.update(chunk, changed.map { world.getBlockAt(it.x, it.y, it.z) })
        if (update != null && update.removed.isEmpty() && update.shown.isEmpty()) return

        world.players.filter { it.isChunkSent(chunkKey) }.forEach { player ->
            val viewer = viewerFor(player, world)
            if (update == null) {
                viewer.byChunk[chunkKey]?.toList()?.let(viewer::hide)
                onChunkSent(player, chunk)
            } else {
                viewer.hide(update.removed + update.shown.map { it.key })
                update.shown.forEach { show(viewer, it) }
            }
        }
    }

    private fun showEntity(player: Player, entity: Entity) {
        val lock = entity.lockData ?: return
        val holder = entity.lockHolder
        show(viewerFor(player, entity.world), holder.key, holder.padlockSpot(locks.lockables), lock, mount = entity as? ArmorStand)
    }

    private fun show(viewer: PadlockViewer, padlock: CachedPadlock) = show(viewer, padlock.key, padlock.spot, padlock.lock, padlock.blocks)

    private fun show(viewer: PadlockViewer, key: LockKey, spot: PadlockSpot, lock: LockData, blocks: List<BlockKey> = emptyList(), mount: Entity? = null) {
        val player = viewer.player
        val accessible = player.canAccess(lock)
        val entity = PadlockPackets.padlock(player.world, spot, lockItem(viewer, accessible), spot.scale ?: locks.config.display.padlock.scale)
        val id = viewer.padlocks[key]?.id ?: entity.id
        val mountPacket = mount?.let { vehicle ->
            val passengers = vehicle.passengers.map { it.entityId } + id
            PadlockPackets.mount(vehicle.entityId, passengers.toIntArray())
        }

        ClientEntities.send(player, ClientEntities.spawn(entity, id) + listOfNotNull(mountPacket))
        viewer.track(key, Padlock(id, spot, accessible, blocks))
    }

    /** Resets the viewer when the player shows up in another world, the client dropped those entities already */
    private fun viewerFor(player: Player, world: World): PadlockViewer {
        val current = viewers[player.uniqueId]
        if (current?.worldId == world.uid) return current

        return PadlockViewer(player, world.uid, current?.holdingLock == true).also { viewers[player.uniqueId] = it }
    }

    // A missing prefab is not cached, prefabs may load after the first padlock is shown
    private fun lockItem(viewer: PadlockViewer, accessible: Boolean): NmsItemStack {
        // The lock item model reads flag 0 as the viewer holding a lock item, and flag 1 as them being able to open the lock
        val flags = listOf(viewer.holdingLock, accessible)
        cachedItems[flags]?.let { return it }

        val item = locks.createLockItem(viewer.player.world) ?: return NmsItemStack.EMPTY
        item.setData(DataComponentTypes.CUSTOM_MODEL_DATA, CustomModelData.customModelData().addFlags(flags).build())
        return CraftItemStack.asNMSCopy(item).also { cachedItems[flags] = it }
    }
}
