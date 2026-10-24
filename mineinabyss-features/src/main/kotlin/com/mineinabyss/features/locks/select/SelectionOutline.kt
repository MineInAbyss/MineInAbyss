package com.mineinabyss.features.locks.select

import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.features.locks.renderBox
import com.mojang.math.Transformation
import net.minecraft.world.level.block.state.BlockState
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.data.type.Skull
import org.bukkit.block.data.type.WallSkull
import org.bukkit.craftbukkit.block.data.CraftBlockData
import org.bukkit.entity.Player
import org.bukkit.util.BoundingBox
import org.joml.Quaternionf
import org.joml.Vector3f

object SelectionOutline {
    val NEW_LOCK_COLOR: Color = Color.fromRGB(0xFFAA00)
    val MANAGED_LOCK_COLOR: Color = Color.fromRGB(0x55FFFF)

    // Pulls the display just inside the block, so the block hides it and only the glow outline shows
    private const val INSET = 0.002

    private val glassState by lazy { (Material.WHITE_STAINED_GLASS.createBlockData() as CraftBlockData).state }

    // These render through a block entity renderer, which a block display draws nothing for
    private val specialRendered = setOf(
        Material.CHEST, Material.TRAPPED_CHEST, Material.ENDER_CHEST, Material.DECORATED_POT, Material.CONDUIT,
    ) + Tag.COPPER_CHESTS.values + Tag.SHULKER_BOXES.values + Tag.BANNERS.values + Tag.ALL_SIGNS.values + Tag.BEDS.values

    fun show(player: Player, blocks: List<Block>, color: Color): Int {
        val single = blocks.singleOrNull()?.takeUnless { it.rendersSpecially() }
        val box = if (single != null) BoundingBox.of(single) else blocks.renderBox()
        val state = single?.let { (it.blockData as CraftBlockData).state } ?: glassState
        return showBox(player, box, state, color)
    }

    fun show(player: Player, box: BoundingBox, color: Color): Int = showBox(player, box, glassState, color)

    private fun showBox(player: Player, box: BoundingBox, state: BlockState, color: Color): Int {
        val scale = Vector3f(
            (box.widthX - 2 * INSET).toFloat(),
            (box.height - 2 * INSET).toFloat(),
            (box.widthZ - 2 * INSET).toFloat(),
        )
        val display = ClientEntities.blockDisplay(player.world).apply {
            setPos(box.minX + INSET, box.minY + INSET, box.minZ + INSET)
            setTransformation(Transformation(Vector3f(), Quaternionf(), scale, Quaternionf()))
            setGlowingTag(true)
            glowColorOverride = color.asRGB()
            blockState = state
        }

        ClientEntities.send(player, ClientEntities.spawn(display))
        return display.id
    }

    private fun Block.rendersSpecially() = type in specialRendered || blockData.let { it is Skull || it is WallSkull }
}
