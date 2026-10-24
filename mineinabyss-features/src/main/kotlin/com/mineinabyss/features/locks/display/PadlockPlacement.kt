package com.mineinabyss.features.locks.display

import com.mineinabyss.features.locks.*
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Directional
import org.bukkit.block.data.Rotatable
import org.bukkit.block.data.type.Chest
import org.bukkit.block.data.type.Crafter
import org.bukkit.block.data.type.DecoratedPot
import org.bukkit.block.data.type.EnderChest
import org.bukkit.block.data.type.Skull
import org.bukkit.entity.*
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import org.joml.Quaternionf
import org.joml.Vector2f
import org.joml.Vector3d
import org.joml.Vector3f
import kotlin.math.abs

// Keeps the padlock from z-fighting with the face it sits on
private const val FACE_GAP = 0.01
// The chest latch sticks out one pixel past the chest's collision box
private const val CHEST_LATCH = 1 / 16.0
// Lifts a floating padlock clear of the block's top, half its height at the default scale plus a little air
private const val TOP_GAP = 0.2

private const val BLOCK_INFO_LIFT = 0.6
private const val ENTITY_INFO_LIFT = 0.5
private const val GROUP_INFO_LIFT = 0.45

private const val FULL = 0.99

// How far above the block's base flames and the enchanting table's floating book reach, its collision box ends lower
private val VISUAL_TOP = mapOf(
    Material.CAMPFIRE to 1.0,
    Material.SOUL_CAMPFIRE to 1.0,
    Material.ENCHANTING_TABLE to 1.1,
)

private const val MIN_ORBIT_HEIGHT = 0.5

private const val HITBOX_MARGIN = 0.05

// Directional blocks whose facing is not a side players look at
private val NO_FRONT = setOf(
    Material.HOPPER, Material.ANVIL, Material.CHIPPED_ANVIL, Material.DAMAGED_ANVIL,
    Material.GRINDSTONE, Material.STONECUTTER, Material.CAMPFIRE, Material.SOUL_CAMPFIRE,
    Material.OBSERVER, Material.PISTON, Material.STICKY_PISTON, Material.REPEATER, Material.COMPARATOR,
    Material.LEVER, Material.TRIPWIRE_HOOK, Material.REDSTONE_WALL_TORCH, Material.CALIBRATED_SCULK_SENSOR,
) + Tag.BUTTONS.values

private const val ARMOR_STAND_LIFT = 0.25f
private const val FRAME_EDGE = 0.3f
private const val FRAME_ROTATION_STEP = (Math.PI / 4).toFloat()

internal fun LockHolder.padlockSpot(lockables: Lockables): PadlockSpot = lockables.claim(this)?.spot(origin, yaw) ?: when (this) {
    is BlockLockHolder -> blockSpot(this)
    is EntityLockHolder -> entitySpot(entity)
}

private fun blockSpot(holder: BlockLockHolder): PadlockSpot {
    val block = holder.anchor
    val box = holder.box
    return when (val data = block.blockData) {
        is Chest, is EnderChest -> onFace(box, (data as Directional).facing, CHEST_LATCH)
        is Rotatable -> {
            // Skulls store the placer's facing as their rotation, so their face looks the opposite way, unlike signs and banners
            val front = if (data is Skull) data.rotation.oppositeFace else data.rotation
            // Floor heads can face 16 directions, so the front is found by projecting onto the head's box
            val direction = front.direction.normalize().toVector3d()
            val reach = box.widthX / 2 / maxOf(abs(direction.x), abs(direction.z))
            facing(box.center.toVector3d().add(direction.mul(reach + FACE_GAP, Vector3d())), direction)
        }

        // The first half of a crafter's orientation is the way its front points, which may be up or down
        is Crafter -> sideOrFloating(holder, box, BlockFace.valueOf(data.orientation.name.substringBefore('_')))
        // Pots face the way their placer looked, so their front points the opposite way
        is DecoratedPot -> onFace(box, data.facing.oppositeFace)
        is Directional -> if (block.type in NO_FRONT) floating(holder, box) else sideOrFloating(holder, box, data.facing)

        else -> floating(holder, box)
    }
}

private fun entitySpot(entity: Entity): PadlockSpot {
    val location = entity.location
    return when (entity) {
        // Mounted, so the client moves it with the stand and only the lift above the seat matters
        is ArmorStand -> PadlockSpot(
            Vector3d(location.x, location.y + entity.height, location.z),
            Vector2f(entity.yaw, entity.pitch),
            billboard = Display.Billboard.VERTICAL,
            translation = Vector3f(0f, ARMOR_STAND_LIFT, 0f),
        )

        is ItemFrame -> {
            // Item frames turn their item about the frame's own axis, which points the other way to the display's, so the roll is negated
            val roll = Quaternionf().rotationZ(-entity.rotation.ordinal * FRAME_ROTATION_STEP)
            // Below the item, turned with it so the padlock never covers what the frame shows
            onFace(entity.boundingBox, entity.facing).copy(translation = Vector3f(0f, -FRAME_EDGE, 0f).rotate(roll), roll = roll)
        }

        is Hanging -> onFace(entity.boundingBox, entity.facing)
        else -> PadlockSpot(
            Vector3d(location.x, entity.boundingBox.maxY + FACE_GAP, location.z), Vector2f(entity.yaw, entity.pitch),
            billboard = Display.Billboard.VERTICAL,
        )
    }
}

private fun CustomLockables.Claim.spot(origin: Vector3d, yaw: Double): PadlockSpot? {
    val padlock = settings?.padlock ?: return bounds?.let(::around)

    return PadlockSpot(
        position = Vector3d(padlock.offset).placedAt(origin, yaw), rotation = Vector2f(yaw.toFloat() + padlock.yaw, 0f),
        billboard = padlock.billboard,
        hitbox = bounds?.clone()?.expand(HITBOX_MARGIN),
        scale = padlock.scale,
    )
}

internal fun groupPadlockSpot(blocks: List<Block>): PadlockSpot {
    val middle = blocks[blocks.size / 2]
    val position = Vector3d(middle.x + 0.5, middle.renderBox().maxY + TOP_GAP, middle.z + 0.5)
    return PadlockSpot(position, billboard = Display.Billboard.VERTICAL)
}

internal fun LockHolder.infoAnchor(lockables: Lockables): Vector3d {
    val claim = lockables.claim(this)
    claim?.settings?.infoOffset?.let { return it.placedAt(origin, yaw) }

    val bounds = claim?.bounds ?: box
    val lift = if (this is BlockLockHolder) BLOCK_INFO_LIFT else ENTITY_INFO_LIFT
    return Vector3d(bounds.centerX, bounds.maxY + lift, bounds.centerZ)
}

private fun sideOrFloating(holder: BlockLockHolder, box: BoundingBox, front: BlockFace): PadlockSpot =
    if (front.modY == 0) onFace(box, front) else floating(holder, box)

internal fun PadlockSpot.groupInfoAnchor(): Vector3d = Vector3d(position.x, position.y + GROUP_INFO_LIFT, position.z)

private fun floating(holder: BlockLockHolder, box: BoundingBox): PadlockSpot {
    val block = holder.anchor
    val visualTop = VISUAL_TOP[block.type]
    if (visualTop == null && box.canOrbit()) return orbit(box)

    return onTop(holder, box, maxOf(box.maxY, block.y + (visualTop ?: 0.0)))
}

private fun around(box: BoundingBox): PadlockSpot =
    if (box.canOrbit()) orbit(box)
    else PadlockSpot(Vector3d(box.centerX, box.maxY + TOP_GAP, box.centerZ), billboard = Display.Billboard.VERTICAL, hitbox = box.clone().expand(HITBOX_MARGIN))

// Circles the box's centre at its widest reach, so the padlock never cuts into the block from any angle
private fun orbit(box: BoundingBox): PadlockSpot {
    val reach = maxOf(box.widthX, box.widthZ) / 2 + FACE_GAP
    return PadlockSpot(
        Vector3d(box.centerX, box.centerY, box.centerZ),
        billboard = Display.Billboard.VERTICAL,
        translation = Vector3f(0f, 0f, reach.toFloat()),
        hitbox = box.clone().expand(HITBOX_MARGIN),
    )
}

private fun onTop(holder: BlockLockHolder, box: BoundingBox, topY: Double): PadlockSpot {
    val top = PadlockSpot(Vector3d(box.centerX, topY + TOP_GAP, box.centerZ), billboard = Display.Billboard.VERTICAL)
    if (holder.blocks.none { it.getRelative(BlockFace.UP).covers() }) return top

    val side = HORIZONTAL_FACES.firstOrNull { face ->
        holder.blocks.all { block -> block.getRelative(face).let { it in holder.blocks || !it.covers() } }
    }
    return side?.let { onFace(box, it) } ?: top
}

private fun Block.covers(): Boolean = isChunkLoaded() && type.isSolid

private fun onFace(box: BoundingBox, face: BlockFace, extra: Double = 0.0): PadlockSpot {
    val position = box.center.add(face.direction.multiply(box.depthAlong(face) / 2 + extra + FACE_GAP))
    return facing(position.toVector3d(), face.direction.toVector3d())
}

private fun facing(position: Vector3d, direction: Vector3d): PadlockSpot {
    val rotation = Location(null, 0.0, 0.0, 0.0).setDirection(Vector.fromJOML(direction))
    return PadlockSpot(position, Vector2f(rotation.yaw, rotation.pitch))
}

private fun BoundingBox.canOrbit() = !isFullCube() && height >= MIN_ORBIT_HEIGHT

private fun BoundingBox.isFullCube() = widthX >= FULL && widthZ >= FULL && height >= FULL

private fun BoundingBox.depthAlong(face: BlockFace) = when {
    face.modX != 0 -> widthX
    face.modY != 0 -> height
    else -> widthZ
}
