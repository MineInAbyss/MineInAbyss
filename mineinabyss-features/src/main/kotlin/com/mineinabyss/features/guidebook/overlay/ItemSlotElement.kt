package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.PlaneView
import com.mineinabyss.features.overlay.shownTo
import com.mineinabyss.idofront.spawning.spawn
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.joml.Matrix4f
import kotlin.math.cos

/**
 * @property FLAT Otherwise perspective shows the side faces of slots off the screen centre
 * @property TILT Displays get directional entity shading on top of their brightness, this tilt lights the item fully whichever way the book faces
 */
class ItemSlotElement(
    override val x: Double,
    override val y: Double,
    override val width: Double,
    override val height: Double,
    private val item: ItemStack,
    private val slot: String,
    private val fill: Double,
) : PlaneElement {
    override val key = "item:$slot:${item.hashCode()}"
    private var display: ItemDisplay? = null

    private fun origin(view: PlaneView) = view.at(x + width / 2, y + height / 2).apply { direction = view.eye.toVector().subtract(toVector()) }

    /** Item displays turn their item half around */
    private fun transformation(view: PlaneView): Matrix4f {
        val size = (height * view.layout.pageHeightBlocks * view.fit * fill).toFloat()
        return Matrix4f()
            .rotateX(TILT.toFloat())
            .rotateY(Math.PI.toFloat())
            .scale(size, size / cos(TILT).toFloat(), size * FLAT)
    }

    override fun spawn(player: Player, view: PlaneView) {
        display = origin(view).spawn<ItemDisplay> {
            setItemStack(item)
            itemDisplayTransform = ItemDisplay.ItemDisplayTransform.GUI
            billboard = Display.Billboard.FIXED
            brightness = Display.Brightness(15, 15)
            setTransformationMatrix(transformation(view))
            isPersistent = false
            isVisibleByDefault = false
        }.shownTo(player)
    }

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        val previous = old as? ItemSlotElement ?: return false
        display = previous.display?.takeIf { it.isValid }?.apply {
            teleport(origin(view))
            setTransformationMatrix(transformation(view))
        } ?: return false
        previous.display = null
        return true
    }

    override fun remove() {
        display?.remove()
        display = null
    }

    private companion object {
        const val FLAT = 0.05f
        const val TILT = -40.0 * Math.PI / 180
    }
}
