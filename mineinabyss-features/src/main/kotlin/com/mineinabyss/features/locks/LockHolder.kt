package com.mineinabyss.features.locks

import com.mineinabyss.components.locks.LockData
import com.mineinabyss.components.locks.lockData
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.block.DoubleChest
import org.bukkit.entity.Entity
import org.bukkit.inventory.BlockInventoryHolder
import org.bukkit.inventory.Inventory
import org.bukkit.util.BoundingBox
import org.joml.Vector3d

sealed interface LockHolder {
    val location: Location
    val key: LockKey
    val origin: Vector3d get() = location.block.lockOrigin
    val yaw: Double get() = location.yaw.toDouble()
    val box: BoundingBox
    fun read(): LockData?
    fun write(data: LockData?)

    /** The holder as it is now, null once it is gone */
    fun refreshed(): LockHolder?
}

data class BlockLockHolder(val blocks: List<Block>) : LockHolder {
    val primary: Block get() = blocks.first()

    val anchor: Block get() = blocks.minWith(compareBy({ it.x }, { it.y }, { it.z }))

    override val location: Location get() = primary.location
    override val key: BlockKey get() = BlockKey(anchor)
    override val box: BoundingBox get() = blocks.renderBox()
    override fun read(): LockData? = blocks.firstNotNullOfOrNull(LockStorage::readBlock)
    override fun write(data: LockData?) = blocks.forEach { LockStorage.writeBlock(it, data) }
    override fun refreshed(): BlockLockHolder = (blocks.firstOrNull { LockStorage.readBlock(it) != null } ?: anchor).lockHolder
}

data class EntityLockHolder(val entity: Entity) : LockHolder {
    override val location: Location get() = entity.location
    override val key: EntityKey get() = EntityKey(entity.uniqueId)
    override val box: BoundingBox get() = entity.boundingBox
    override fun read(): LockData? = entity.lockData
    override fun write(data: LockData?) {
        entity.lockData = data
    }
    override fun refreshed(): EntityLockHolder? = takeIf { entity.isValid }
}

val Block.lockHolder: BlockLockHolder get() = BlockLockHolder(listOfNotNull(this, linkedHalf()))

val Entity.lockHolder: EntityLockHolder get() = EntityLockHolder(this)

val Inventory.lockHolder: BlockLockHolder?
    get() = when (val holder = getHolder(false)) {
        is BlockInventoryHolder -> holder.block.lockHolder
        is DoubleChest -> (holder.getLeftSide(false) as? BlockInventoryHolder)?.block?.lockHolder
        else -> null
    }

val Block.lock: LockData? get() = lockHolder.read()

val Block.isLocked: Boolean get() = lock != null
