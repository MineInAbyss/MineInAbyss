package com.mineinabyss.features.locks

import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import java.util.*

sealed interface LockKey {
    val chunkKey: Long?
}

data class BlockKey(val worldId: UUID, val x: Int, val y: Int, val z: Int) : LockKey {
    constructor(block: Block) : this(block.world.uid, block.x, block.y, block.z)

    override val chunkKey: Long get() = Chunk.getChunkKey(x shr 4, z shr 4)

    fun block(): Block? = Bukkit.getWorld(worldId)?.getBlockAt(x, y, z)
}

data class EntityKey(val uuid: UUID) : LockKey {
    override val chunkKey: Long? = null

    fun entity(): Entity? = Bukkit.getEntity(uuid)?.takeIf { it.isValid }
}

data class GroupKey(val anchor: BlockKey) : LockKey {
    override val chunkKey: Long get() = anchor.chunkKey
}
