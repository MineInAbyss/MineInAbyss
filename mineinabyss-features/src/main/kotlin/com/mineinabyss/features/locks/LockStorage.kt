package com.mineinabyss.features.locks

import com.mineinabyss.components.locks.*
import com.mineinabyss.deeperworld.sections.correspondingLocation
import com.mineinabyss.features.abyss
import com.mineinabyss.geary.papermc.withGeary
import com.mineinabyss.idofront.plugin.Plugins
import com.nexomc.customblockdata.CustomBlockData
import org.bukkit.Chunk
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.TileState
import org.bukkit.persistence.PersistentDataType
import java.util.*

object LockStorage {
    private val deeperWorld by lazy { Plugins.isEnabled("DeeperWorld") }

    // CustomBlockData.getBlocksWithCustomData reads x from the empty text before the "x" in keys like x5y64z3, so it never finds a block
    private val CHUNK_DATA_KEY = Regex("""x(\d+)y(-?\d+)z(\d+)""")

    // CustomBlockData keys use the plugin's namespace, which Bukkit derives from its lowercased name
    private val chunkDataNamespace by lazy { abyss.name.lowercase(Locale.ROOT) }

    private val blockTypeKey by lazy { NamespacedKey(abyss, "lock_block_type") }

    /**
     * The copy of a block in a linked section, null without DeeperWorld.
     * Its sync mirrors breaks and container contents between the copies, so both have to carry the lock
     */
    fun mirrorOf(block: Block): Block? = if (deeperWorld) DeeperWorldMirrors.mirror(block) else null

    /** Chunk data outlives blocks changed without events, so a lock whose block type changed since it was written is dropped here */
    fun readBlock(block: Block): LockData? {
        val state = block.getState(false)
        if (state is TileState) return state.lockData
        if (!CustomBlockData.hasCustomBlockData(block, abyss)) return null

        val chunkData = CustomBlockData(block, abyss)
        if (isStale(block, chunkData)) {
            chunkData.clear()
            return null
        }

        return block.withGeary { chunkData.decodeLock() }
    }

    fun writeBlock(block: Block, data: LockData?) {
        if (data == null) {
            val removed = readBlock(block)
            writeSingle(block, null)
            removed?.let { clearMirror(block, it) }
            return
        }

        writeSingle(block, data)
        mirrorOf(block)?.takeIf { it.type == block.type }?.let { writeSingle(it, data) }
    }

    /**
     * Drops the copy of [removed] from the block linked to [block], so it cannot be honoured or refunded a second time.
     * A lock with another owner is left alone, the sections are out of sync and it belongs to something else
     */
    fun clearMirror(block: Block, removed: LockData) {
        val mirror = mirrorOf(block) ?: return
        val lock = readBlock(mirror) ?: return
        if (lock == removed || (lock.owner == removed.owner && mirror.type == block.type)) writeSingle(mirror, null)
    }

    /**
     * For the linked copy of [block] a section sync is about to overwrite, which sets blocks without any event.
     * A change in place, like lighting a campfire, keeps the lock
     *
     * @param placed the type the copy becomes, null when it is removed
     * @return the copy when it lost a lock
     */
    fun clearOverwrittenMirror(block: Block, placed: Material?): Block? {
        val mirror = mirrorOf(block) ?: return null
        if (placed?.sameBlockAs(mirror.type) == true || readBlock(mirror) == null) return null

        writeSingle(mirror, null)
        return mirror
    }

    private fun writeSingle(block: Block, data: LockData?) {
        if (block.writeTileLock(data)) return

        val chunkData = CustomBlockData(block, abyss)
        if (data == null) return chunkData.clear()

        block.withGeary { chunkData.writeLock(data) }
        chunkData.set(blockTypeKey, PersistentDataType.STRING, block.type.key.asString())
    }

    private fun isStale(block: Block, chunkData: CustomBlockData): Boolean {
        val written = chunkData.get(blockTypeKey, PersistentDataType.STRING) ?: return true
        return Material.matchMaterial(written)?.sameBlockAs(block.type) != true
    }

    fun blocksWithChunkData(chunk: Chunk): List<Block> = chunk.persistentDataContainer.keys
        .filter { it.namespace == chunkDataNamespace }
        .mapNotNull { CHUNK_DATA_KEY.matchEntire(it.key)?.destructured }
        .map { (x, y, z) -> chunk.getBlock(x.toInt(), y.toInt(), z.toInt()) }

    fun clearRemovedBlock(block: Block) {
        if (block.getState(false) is TileState) return
        if (CustomBlockData.hasCustomBlockData(block, abyss)) CustomBlockData(block, abyss).clear()
    }

    // Not being lockable is not enough, custom blocks are not recognised before Nexo loads and config lists may change
    fun clearIfGone(block: Block) {
        if (block.isChunkLoaded()) readBlock(block)
    }
}

private val COPPER_STAGES = listOf("exposed_", "weathered_", "oxidized_")

// Anvils chip and copper weathers or gets waxed in place, the lock stays with the block through those
internal fun Material.sameBlockAs(other: Material): Boolean {
    if (this == other) return true
    if (Tag.ANVIL.isTagged(this) && Tag.ANVIL.isTagged(other)) return true
    fun unweathered(type: Material) = COPPER_STAGES.fold(type.key.key.removePrefix("waxed_")) { key, stage -> key.removePrefix(stage) }
    return unweathered(this) == unweathered(other)
}

/** Only loaded while DeeperWorld is enabled, so the locks feature still loads without it */
private object DeeperWorldMirrors {
    fun mirror(block: Block): Block? = block.location.correspondingLocation?.block
}
