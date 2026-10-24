package com.mineinabyss.features.locks

import com.mineinabyss.components.locks.Lockable
import net.minecraft.core.BlockPos
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.type.Chest
import org.bukkit.block.data.type.Door
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.entity.Entity
import org.bukkit.util.BoundingBox
import org.joml.Vector3d
import kotlin.math.cos
import kotlin.math.sin

internal val HORIZONTAL_FACES = listOf(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)
internal val ALL_FACES = HORIZONTAL_FACES + BlockFace.UP + BlockFace.DOWN

// Reading a block in an unloaded chunk would load it
internal fun Block.isChunkLoaded() = world.isChunkLoaded(x shr 4, z shr 4)

internal fun Block.distanceSquared(location: Location): Double {
    val dx = x + 0.5 - location.x
    val dy = y + 0.5 - location.y
    val dz = z + 0.5 - location.z
    return dx * dx + dy * dy + dz * dz
}

// Blocks without collision, like wire and buttons, use their outline so what is drawn around them hugs what players see
internal fun Block.renderBox(): BoundingBox {
    val collision = boundingBox
    if (collision.volume > 0) return collision

    val level = (world as CraftWorld).handle
    val pos = BlockPos(x, y, z)
    val shape = level.getBlockState(pos).getShape(level, pos)
    if (shape.isEmpty) return BoundingBox.of(this)

    val bounds = shape.bounds()
    return BoundingBox(x + bounds.minX, y + bounds.minY, z + bounds.minZ, x + bounds.maxX, y + bounds.maxY, z + bounds.maxZ)
}

internal fun List<Block>.renderBox(): BoundingBox = map { it.renderBox() }.reduce(BoundingBox::union)

fun Block.linkedHalf(): Block? = when (val data = blockData) {
    is Chest -> when (data.type) {
        Chest.Type.SINGLE -> null
        Chest.Type.LEFT -> data.facing.clockwise()
        Chest.Type.RIGHT -> data.facing.clockwise().oppositeFace
    }?.let(::getRelative)?.takeIf { it.type.connectsAsChestTo(type) }

    is Door -> getRelative(if (data.half == Bisected.Half.BOTTOM) BlockFace.UP else BlockFace.DOWN)
        .takeIf { it.type == type }

    else -> null
}

/** Copper chests connect across oxidation levels and waxing, like vanilla CopperChestBlock.chestCanConnectTo */
fun Material.connectsAsChestTo(other: Material): Boolean =
    this == other || (Tag.COPPER_CHESTS.isTagged(this) && Tag.COPPER_CHESTS.isTagged(other))

private fun BlockFace.clockwise() = HORIZONTAL_FACES[(HORIZONTAL_FACES.indexOf(this) + 1) % HORIZONTAL_FACES.size]

val Block.lockOrigin: Vector3d get() = Vector3d(x + 0.5, y.toDouble(), z + 0.5)

/** Bottom centre of the block the entity stands in, Nexo counts furniture hitbox offsets from there */
val Entity.lockOrigin: Vector3d get() = location.block.lockOrigin

/** Where this offset of a [Lockable] ends up for something at [origin] turned by [yaw] */
internal fun Vector3d.placedAt(origin: Vector3d, yaw: Double): Vector3d =
    groundRotate(x, z, yaw).add(origin.x, origin.y + y, origin.z)

internal fun Lockable.Hitbox.boxAt(origin: Vector3d, yaw: Double): BoundingBox {
    val bottom = Vector3d(offset).placedAt(origin, yaw)
    val halfX = size.x / 2.0
    val halfZ = size.z / 2.0
    val corners = listOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1).map { (sx, sz) -> groundRotate(sx * halfX, sz * halfZ, yaw) }
    return BoundingBox(
        bottom.x + corners.minOf { it.x }, bottom.y, bottom.z + corners.minOf { it.z },
        bottom.x + corners.maxOf { it.x }, bottom.y + size.y, bottom.z + corners.maxOf { it.z },
    )
}

// Nexo's BlockLocation.groundRotate, which flips z before turning
private fun groundRotate(x: Double, z: Double, yaw: Double): Vector3d {
    val radians = Math.toRadians(yaw)
    return Vector3d(x * cos(radians) + z * sin(radians), 0.0, x * sin(radians) - z * cos(radians))
}
