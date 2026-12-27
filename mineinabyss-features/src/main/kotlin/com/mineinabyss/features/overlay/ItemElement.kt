package com.mineinabyss.features.overlay

import com.mineinabyss.idofront.spawning.spawn
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector2f
import org.joml.Vector3f
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos

/**
 * An item as tall as its placement
 * @property light Light level it is shown in, from 0 to 15
 */
class ItemElement(
    id: String,
    private val item: ItemStack,
    placement: Placement,
    private val light: Int = 15,
    override val tooltip: (() -> List<Component>)? = null,
) : RetainedElement<ItemDisplay>("item:$id", placement) {
    override fun create(at: Location, player: Player, configure: ItemDisplay.() -> Unit) = at.spawn<ItemDisplay> {
        itemDisplayTransform = ItemDisplay.ItemDisplayTransform.GUI
        redraw(this)
        isPersistent = false
        isVisibleByDefault = false
        configure()
    }.shownTo(player)

    override fun redraw(display: ItemDisplay) {
        display.setItemStack(item)
        display.brightness = Display.Brightness(light, light)
    }

    override fun transformation(at: Vector3f, size: Vector2f, eye: Float): Transformation {
        val toEye = Vector3f(0f, 0f, eye).sub(at).normalize()
        val rotation = Quaternionf()
            .rotationYXZ(atan2(toEye.x, toEye.z), -asin(toEye.y), 0f)
            .rotateX(TILT.toFloat())
            // Item displays turn their item half around
            .rotateY(Math.PI.toFloat())
        return Transformation(at, rotation, Vector3f(size.y, size.y / cos(TILT).toFloat(), size.y * FLAT), Quaternionf())
    }

    private companion object {
        /** Otherwise perspective shows the side faces of items off the screen centre */
        const val FLAT = 0.05f

        /**
         * Displays get directional entity shading on top of their brightness, this tilt lights the item fully whichever way the page faces.
         * It leaves the item a little deeper than its placement
         */
        const val TILT = -40.0 * Math.PI / 180
    }
}
