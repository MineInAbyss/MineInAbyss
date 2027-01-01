package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.overlay.FigureLook
import com.mineinabyss.features.overlay.Figures
import com.mineinabyss.features.overlay.Overlays
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.PlaneLayout
import com.mineinabyss.features.overlay.PlaneView
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.attribute.Attribute
import org.bukkit.block.Block
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Mannequin
import org.bukkit.entity.Player

class MannequinElement(
    override val x: Double,
    override val y: Double,
    override val width: Double,
    override val height: Double,
    private val viewer: Player,
    private val look: FigureLook,
    private val turn: Float,
    override val onClick: () -> Unit,
) : TurnableElement {
    override val key = "mannequin"
    private var mannequin: Mannequin? = null
    private var backpack: ArmorStand? = null
    private var light: Block? = null

    private fun scale(view: PlaneView): Double {
        val heightBlocks = height * view.layout.pageHeightBlocks / Figures.HEIGHT
        return heightBlocks * DEPTH / PlaneLayout.PLANE_DISTANCE * view.fit
    }

    private fun origin(view: PlaneView) = view.at(x + width / 2, y + height, DEPTH).apply {
        direction = view.eye.toVector().subtract(toVector()).setY(0)
        yaw += turn
        pitch = 0f
    }

    /** A passenger of a player sits at the top of its hitbox, scaled with it */
    private fun standOrigin(at: Location, view: PlaneView) = at.clone().add(0.0, Figures.HEIGHT * scale(view), 0.0)

    override fun spawn(player: Player, view: PlaneView) {
        val at = origin(view)
        mannequin = Figures.mannequin(player, look, at, scale(view))
        equipCosmetics(view, at)
        lightUp(at)
    }

    /** A mannequin cannot override its brightness like a display */
    private fun lightUp(at: Location) {
        val session = Overlays.session(viewer) ?: return
        val block = at.block.takeIf { session.canFake(it) && it != light } ?: return
        clearLight()
        session.fake(block, LIGHT)
        light = block
    }

    /** After the session closed it already restored every block it faked */
    private fun clearLight() {
        val block = light ?: return
        Overlays.session(viewer)?.unfake(block)
        light = null
    }

    /** The same slot HMCCosmetics puts the backpack in on the real player */
    private fun equipCosmetics(view: PlaneView, at: Location) {
        val backpackItem = look.backpack
        if (backpackItem == null) {
            backpack?.remove()
            backpack = null
            return
        }

        val stand = backpack?.takeIf { it.isValid }
            ?: Figures.stand(viewer, standOrigin(at, view), scale(view)).also { backpack = it }
        stand.equipment.setHelmet(backpackItem)
    }

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        val previous = old as? MannequinElement ?: return false
        light = previous.light
        previous.light = null
        val figure = previous.mannequin?.takeIf { it.isValid } ?: return false
        mannequin = figure
        backpack = previous.backpack
        previous.mannequin = null
        previous.backpack = null

        val at = origin(view)
        figure.teleport(at)
        figure.bodyYaw = at.yaw
        figure.getAttribute(Attribute.SCALE)?.baseValue = scale(view)
        backpack?.teleport(standOrigin(at, view))
        backpack?.getAttribute(Attribute.SCALE)?.baseValue = scale(view)
        equipCosmetics(view, at)
        lightUp(at)

        return true
    }

    override fun rotate(degrees: Float) {
        val figure = mannequin ?: return
        val yaw = figure.yaw + degrees
        figure.setRotation(yaw, 0f)
        figure.bodyYaw = yaw
        backpack?.setRotation(yaw, 0f)
    }

    override fun remove() {
        listOfNotNull(mannequin, backpack).forEach { it.remove() }
        clearLight()
        mannequin = null
        backpack = null
    }

    private companion object {
        /** Far enough behind the text plane that a turned figure never crosses it */
        const val DEPTH = PlaneLayout.PLANE_DISTANCE + 0.8

        /** Light blocks default to level 15 */
        val LIGHT = Material.LIGHT.createBlockData()
    }
}
