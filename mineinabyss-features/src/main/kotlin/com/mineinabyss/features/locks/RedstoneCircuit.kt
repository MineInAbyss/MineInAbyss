package com.mineinabyss.features.locks

import com.mineinabyss.components.locks.LockData
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Directional
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.RedstoneWire
import org.bukkit.entity.Player

private val PARTS = setOf(
    Material.REDSTONE_WIRE, Material.REPEATER, Material.COMPARATOR, Material.REDSTONE_TORCH, Material.REDSTONE_WALL_TORCH,
    Material.REDSTONE_BLOCK, Material.OBSERVER, Material.TARGET, Material.LEVER, Material.TRIPWIRE_HOOK, Material.TRIPWIRE,
    Material.DAYLIGHT_DETECTOR, Material.SCULK_SENSOR, Material.CALIBRATED_SCULK_SENSOR, Material.LIGHTNING_ROD,
    Material.REDSTONE_LAMP, Material.NOTE_BLOCK, Material.PISTON, Material.STICKY_PISTON, Material.PISTON_HEAD,
    Material.DISPENSER, Material.DROPPER, Material.CRAFTER, Material.HOPPER,
) + Tag.BUTTONS.values + Tag.PRESSURE_PLATES.values

// Connections are approximated from block placement rather than actual power, which is cheap and errs towards connecting
class RedstoneCircuit(private val lockables: Lockables) {
    // A custom block made from a note block or tripwire carries no signal of its own
    fun isPart(block: Block) = block.type in PARTS && !lockables.isCustom(block)

    fun connected(part: Block): List<Block> = buildSet {
        fun addPart(block: Block) {
            if (block != part && block.isChunkLoaded() && isPart(block)) add(block)
        }

        val wire = part.blockData as? RedstoneWire
        if (wire != null) HORIZONTAL_FACES.forEach { face ->
            val side = part.getRelative(face)
            when (wire.getFace(face)) {
                RedstoneWire.Connection.UP -> addPart(side.getRelative(BlockFace.UP))
                RedstoneWire.Connection.SIDE -> {
                    addPart(side)
                    val below = side.getRelative(BlockFace.DOWN)
                    if (below.isChunkLoaded() && below.type == Material.REDSTONE_WIRE) addPart(below)
                }
                else -> {}
            }
        } else inputsAndOutputs(part).forEach { face ->
            val neighbour = part.getRelative(face)
            if (neighbour.isChunkLoaded() && neighbour.connectsToward(face.oppositeFace)) addPart(neighbour)
        }

        linkedSolids(part).filter { it.isChunkLoaded() && it.type.isOccluding }.forEach { solid ->
            ALL_FACES.map(solid::getRelative).filter { it.isChunkLoaded() && isPart(it) && solid in linkedSolids(it) }.forEach(::addPart)
        }
    }.toList()

    private fun inputsAndOutputs(part: Block): List<BlockFace> = when (part.type) {
        Material.REPEATER, Material.COMPARATOR, Material.OBSERVER -> (part.blockData as? Directional)?.facing?.let { listOf(it, it.oppositeFace) }.orEmpty()
        else -> ALL_FACES
    }

    private fun Block.connectsToward(face: BlockFace): Boolean {
        if (!isPart(this)) return false

        val wire = blockData as? RedstoneWire ?: return face in inputsAndOutputs(this)
        return face in HORIZONTAL_FACES && wire.getFace(face) != RedstoneWire.Connection.NONE
    }

    fun walk(start: Block, follow: (Block) -> Boolean): Set<Block> {
        val found = linkedSetOf(start)
        val queue = ArrayDeque(listOf(start))

        while (queue.isNotEmpty()) {
            connected(queue.removeFirst()).filter { it !in found && follow(it) }.forEach {
                found += it
                queue += it
            }
        }

        return found
    }

    fun foreignNeighbour(part: Block, player: Player): LockData? =
        connected(part).firstNotNullOfOrNull { it.lock?.takeIf { lock -> lock.protectsFrom(player) } }

    private fun linkedSolids(part: Block): List<Block> {
        val data = part.blockData
        return when (part.type) {
            Material.REPEATER, Material.COMPARATOR -> inputsAndOutputs(part).map(part::getRelative)
            Material.REDSTONE_TORCH -> listOf(part.getRelative(BlockFace.DOWN), part.getRelative(BlockFace.UP))
            Material.REDSTONE_WALL_TORCH -> listOfNotNull(part.attachedTo(), part.getRelative(BlockFace.UP))
            // An observer watches its facing side and outputs from its back
            Material.OBSERVER -> (data as? Directional)?.let { listOf(part.getRelative(it.facing.oppositeFace)) }.orEmpty()
            Material.REDSTONE_WIRE -> (data as? RedstoneWire)?.let { wire ->
                HORIZONTAL_FACES.filter { wire.getFace(it) == RedstoneWire.Connection.SIDE }.map(part::getRelative)
            }.orEmpty() + part.getRelative(BlockFace.DOWN)
            else -> if (data is FaceAttachable) listOfNotNull(part.attachedTo()) else emptyList()
        }
    }
}
