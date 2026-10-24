package com.mineinabyss.features.locks.display

import com.mineinabyss.components.locks.LockData
import com.mineinabyss.features.locks.*
import org.bukkit.Chunk
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.block.data.type.Chest
import java.util.*

/** @property blocks every block the padlock stands for, the members of a group or both halves of a double chest */
internal data class CachedPadlock(val key: LockKey, val spot: PadlockSpot, val lock: LockData, val blocks: List<BlockKey>)

/** @property shown padlocks that are new or changed, to be sent again in place of the old ones */
internal class ChunkUpdate(val removed: List<LockKey>, val shown: List<CachedPadlock>)

internal class LockedChunkIndex(private val locks: LocksModule) {
    private val cache = mutableMapOf<UUID, MutableMap<Long, List<CachedPadlock>>>()

    fun invalidate(worldId: UUID, chunkKey: Long) {
        cache[worldId]?.remove(chunkKey)
    }

    fun onWorldUnloaded(world: World) {
        cache.remove(world.uid)
    }

    fun clear() = cache.clear()

    fun lockedIn(chunk: Chunk): List<CachedPadlock> {
        val worldCache = cache.getOrPut(chunk.world.uid) { mutableMapOf() }
        worldCache[chunk.chunkKey]?.let { return it }

        val chunkData = LockStorage.blocksWithChunkData(chunk)
        chunkData.forEach(LockStorage::clearIfGone)
        val candidates = chunk.getTileEntities({ locks.lockables.isLockable(it) }, false).map { it.block } +
                chunkData.filter { locks.lockables.isLockable(it) }

        val (wireBlocks, others) = candidates.partition { it.type == Material.REDSTONE_WIRE }
        val (found, complete) = padlocksOf(others)
        val padlocks = found + groupWires(readWires(wireBlocks))
        if (complete) worldCache[chunk.chunkKey] = padlocks
        return padlocks
    }

    /**
     * Updates only the padlocks of [changed] blocks in [chunk], and every wire group in it when wire is involved.
     * Null when the chunk was not indexed yet, it has to be scanned whole then
     */
    fun update(chunk: Chunk, changed: List<Block>): ChunkUpdate? {
        val worldCache = cache[chunk.world.uid] ?: return null
        val before = worldCache[chunk.chunkKey] ?: return null

        val touched = changed.mapTo(mutableSetOf(), ::BlockKey)
        val stale = before.filter { padlock -> padlock.blocks.any { it in touched } }
        val regroup = stale.any { it.key is GroupKey } || changed.any { it.type == Material.REDSTONE_WIRE }

        val staleBlocks = stale.filter { it.key !is GroupKey }.flatMap { it.blocks }.mapNotNull { it.block() }
        val candidates = (changed + staleBlocks).filter { it.x shr 4 == chunk.x && it.z shr 4 == chunk.z && it.type != Material.REDSTONE_WIRE && locks.lockables.isLockable(it) }
        val (found, complete) = padlocksOf(candidates)
        val groups = if (regroup) groupWires(readWires(wiresIn(chunk))) else emptyList()
        val kept = before.filter { it !in stale && !(regroup && it.key is GroupKey) }
        val after = (kept + found + groups).associateBy { it.key }

        if (complete) worldCache[chunk.chunkKey] = after.values.toList() else worldCache.remove(chunk.chunkKey)

        val previous = before.associateBy { it.key }
        return ChunkUpdate(
            removed = previous.keys.filter { it !in after },
            shown = after.values.filter { it != previous[it.key] },
        )
    }

    /** @return the padlocks and whether every candidate could be resolved */
    private fun padlocksOf(candidates: List<Block>): Pair<List<CachedPadlock>, Boolean> {
        // Resolving the other half would load its chunk, the padlock shows up once that chunk is sent instead
        val (ready, pending) = candidates.partition { it.linkedHalfLoaded() }
        val found = ready.map { it.lockHolder }.distinctBy { it.key }.mapNotNull { holder ->
            holder.read()?.let { CachedPadlock(holder.key, holder.padlockSpot(locks.lockables), it, holder.blocks.map(::BlockKey)) }
        }

        return found to pending.isEmpty()
    }

    private fun wiresIn(chunk: Chunk): List<Block> = LockStorage.blocksWithChunkData(chunk)
        .filter { it.type == Material.REDSTONE_WIRE && locks.lockables.isLockable(it) }

    private fun readWires(wires: List<Block>): Map<Block, LockData> =
        wires.mapNotNull { block -> LockStorage.readBlock(block)?.let { block to it } }.toMap()

    private fun groupWires(wires: Map<Block, LockData>): List<CachedPadlock> = buildList {
        val left = wires.keys.sortedWith(compareBy({ it.y }, { it.x }, { it.z })).toMutableSet()

        while (left.isNotEmpty()) {
            val start = left.first()
            val owner = wires.getValue(start).owner
            val run = locks.circuit.walk(start) { it in left && wires[it]?.owner == owner }
            left.removeAll(run)
            run.chunked(locks.config.wireGroupSize.coerceAtLeast(1)).forEach { group ->
                val members = group.map(::BlockKey)
                add(CachedPadlock(GroupKey(members.first()), groupPadlockSpot(group), wires.getValue(group.first()), members))
            }
        }
    }
}

private fun Block.linkedHalfLoaded(): Boolean {
    val data = blockData as? Chest
    return data == null || data.type == Chest.Type.SINGLE ||
            HORIZONTAL_FACES.all { face -> world.isChunkLoaded((x + face.modX) shr 4, (z + face.modZ) shr 4) }
}
