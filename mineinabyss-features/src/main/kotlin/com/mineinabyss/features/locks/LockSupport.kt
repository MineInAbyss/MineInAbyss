package com.mineinabyss.features.locks

import com.mineinabyss.components.locks.lockData
import net.minecraft.core.BlockPos
import net.minecraft.world.level.block.EnchantingTableBlock.BOOKSHELF_OFFSETS
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Bisected
import org.bukkit.block.data.Directional
import org.bukkit.block.data.FaceAttachable
import org.bukkit.block.data.type.Door
import org.bukkit.block.data.type.PistonHead
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Hanging
import org.bukkit.entity.Player
import org.bukkit.util.BoundingBox

private val FLOOR_ATTACHED = setOf(
    Material.REDSTONE_WIRE, Material.REPEATER, Material.COMPARATOR, Material.REDSTONE_TORCH,
) + Tag.PRESSURE_PLATES.values

private val WALL_ATTACHED = setOf(Material.REDSTONE_WALL_TORCH, Material.TRIPWIRE_HOOK)

// Attach like buttons but stay put without support
private val FREE_STANDING = setOf(Material.GRINDSTONE)

// Largest painting is 4 blocks wide, so anything hanging on a block is within this of its centre
private const val HANGING_REACH = 2.5

// Keeps a painting from counting as hung on the blocks beside the ones behind it
private const val EDGE = 0.01

// Pushing or pulling into a block counts for armor stands within half a block of it
private const val STAND_REACH = 0.5

internal fun Block.attachedTo(): Block? {
    val data = blockData
    return when {
        type in FREE_STANDING -> null
        type in FLOOR_ATTACHED -> getRelative(BlockFace.DOWN)
        type in WALL_ATTACHED -> (data as? Directional)?.let { getRelative(it.facing.oppositeFace) }
        data is Door && data.half == Bisected.Half.BOTTOM -> getRelative(BlockFace.DOWN)
        data is FaceAttachable && data is Directional -> when (data.attachedFace) {
            FaceAttachable.AttachedFace.FLOOR -> getRelative(BlockFace.DOWN)
            FaceAttachable.AttachedFace.CEILING -> getRelative(BlockFace.UP)
            FaceAttachable.AttachedFace.WALL -> getRelative(data.facing.oppositeFace)
        }

        else -> null
    }
}

internal fun Block.supportedBlocks(): List<Block> =
    ALL_FACES.map(this::getRelative).filter { it.isChunkLoaded() && it.attachedTo() == this } +
        listOfNotNull((blockData as? PistonHead)?.let { getRelative(it.facing.oppositeFace) })

internal fun Block.holdsUpLocked(player: Player?): Boolean =
    holdsUpLockedBlock(player) || this in holdingLockedHanging(listOf(this), player)

internal fun Block.holdsUpLockedBlock(player: Player?): Boolean = supportedBlocks().any { it.lock.protectsFrom(player) }

/** The blocks among [blocks] holding up a hanging entity locked against [player], found with one entity search for all of them */
internal fun holdingLockedHanging(blocks: Collection<Block>, player: Player? = null): Set<Block> {
    val area = blocks.filter { it.isChunkLoaded() }.map { BoundingBox.of(it) }.reduceOrNull(BoundingBox::union) ?: return emptySet()

    val hanging = blocks.first().world.getNearbyEntities(area.expand(HANGING_REACH)) { it is Hanging && it.lockData.protectsFrom(player) }
        .filterIsInstance<Hanging>()
    if (hanging.isEmpty()) return emptySet()

    return blocks.filterTo(mutableSetOf()) { block -> hanging.any { it.hangsOn(block) } }
}

/** Whether a locked armor stand stands in or touches any of [blocks], found with one entity search for all of them */
internal fun touchesLockedArmorStand(blocks: Collection<Block>): Boolean {
    val boxes = blocks.map { BoundingBox.of(it).expand(STAND_REACH) }
    val area = boxes.reduceOrNull(BoundingBox::union) ?: return false

    return blocks.first().world.getNearbyEntities(area) { it is ArmorStand && it.lockData != null }
        .any { stand -> boxes.any { it.overlaps(stand.boundingBox) } }
}

private fun Hanging.hangsOn(block: Block) =
    boundingBox.shift(attachedFace.direction.multiply(0.5)).overlaps(BoundingBox.of(block).expand(-EDGE))

internal fun Block.powersLockedTable(player: Player?): Boolean {
    if (!Tag.ENCHANTMENT_POWER_PROVIDER.isTagged(type)) return false

    return BOOKSHELF_OFFSETS.any { getRelative(-it.x, -it.y, -it.z).isLockedTableFed(it, player) }
}

/** Whether this block is the gap a bookshelf powers a locked table through, so filling it would cut the bookshelf off */
internal fun Block.shieldsLockedTable(player: Player?): Boolean = BOOKSHELF_OFFSETS.any {
    getRelative(-(it.x / 2), -it.y, -(it.z / 2)).isLockedTableFed(it, player, gapChecked = true)
}

// Vanilla EnchantingTableBlock.isValidBookShelf, without loading chunks: the bookshelf powers through the block halfway to it
private fun Block.isLockedTableFed(offset: BlockPos, player: Player?, gapChecked: Boolean = false): Boolean {
    if (!isChunkLoaded() || type != Material.ENCHANTING_TABLE) return false

    val bookshelf = getRelative(offset.x, offset.y, offset.z)
    if (!bookshelf.isChunkLoaded() || !Tag.ENCHANTMENT_POWER_PROVIDER.isTagged(bookshelf.type)) return false

    val gap = getRelative(offset.x / 2, offset.y, offset.z / 2)
    if (!gapChecked && !Tag.ENCHANTMENT_POWER_TRANSMITTER.isTagged(gap.type)) return false

    return lock.protectsFrom(player)
}
