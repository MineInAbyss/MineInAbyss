package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.HOVER_GROWTH
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.PlaneLayout
import com.mineinabyss.features.overlay.PlaneView
import com.mineinabyss.features.overlay.moveTo
import com.mineinabyss.features.overlay.spawnText
import com.mineinabyss.features.overlay.spriteTransformation
import kotlin.random.Random
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.util.Transformation
import org.joml.Math
import org.joml.Quaternionf
import org.joml.Vector2f

/** In degrees, 0 faces the viewer */
internal const val START_TURN = -40f

/** Of the tile. A model is measured for a full turn, so from one side it is narrower than that */
private const val MODEL_WIDTH = 1.15
private const val MODEL_HEIGHT = 0.87

/** In degrees to either side */
private const val MAX_TILT = 18.0

class MobTile(
    private val creature: Creature,
    area: Box,
    private val style: GuideStyle,
    override val tooltip: () -> List<Component>,
    override val onClick: (() -> Unit)?,
) : MobModelElement(
    area.run { Box(x + w * (1 - MODEL_WIDTH) / 2, y + h * (1 - MODEL_HEIGHT) / 2, w * MODEL_WIDTH, h * MODEL_HEIGHT) },
    creature, START_TURN, creature.look.depth, creature.look.reach,
    tint = if (creature.hasEntry) null else Color.fromRGB(TextColor.fromHexString(style.colors.smudge)!!.value()),
) {
    override val key = "mob:${creature.mob.id}:${creature.look}:${area.x}:${area.y}"
    private val emote = Emotes.get(GuideAssets.STAMP)
    private var stamp: TextDisplay? = null

    override fun spawn(player: Player, view: PlaneView) {
        super.spawn(player, view)
        val model = model ?: return
        if (creature.look != MobLook.COMPLETE) return

        val at = stampOrigin()
        stamp = at.spawnText(player, Emotes.component(emote, TextColor.fromHexString(style.colors.stamp))) {
            lineWidth = Int.MAX_VALUE
            billboard = Display.Billboard.FIXED
            // Makes text.fsh leave out pixels for the page shader to fill in
            textOpacity = 127
            transformation = stampTransformation(at)
        }.also(model::carry)
    }

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        if (!super.adopt(old, view)) return false

        val previous = old as MobTile
        stamp = previous.stamp
        previous.stamp = null
        stamp?.moveTo(stampTransformation(stampOrigin()), 0)
        return true
    }

    /** The server sends the position of the stamp again every 60 ticks, which takes it off the model if it is an old one */
    override fun settle() {
        stamp?.teleport(stampOrigin())
    }

    private fun stampOrigin() = anchor.apply { setRotation(view.eye.yaw + 180, -view.eye.pitch) }

    /** From the origin to the middle of the tile, as the display sees it */
    private fun stampTransformation(origin: Location): Transformation {
        val turn = Quaternionf().rotationYXZ(Math.toRadians(-origin.yaw), Math.toRadians(origin.pitch), 0f)
        val offset = view.at(x + width / 2, y + height / 2, GuideAssets.STAMP_DISTANCE).subtract(origin).toVector().toVector3f()
        val zoom = view.fit * GuideAssets.STAMP_DISTANCE / PlaneLayout.PLANE_DISTANCE
        val h = style.layout.bestiary.stamp * view.layout.pageHeightBlocks * zoom
        val size = Vector2f((h * Emotes.bounds(emote).textureWidth / emote.height).toFloat(), h.toFloat())
        val tilt = Random(creature.mob.id.hashCode()).nextDouble(-MAX_TILT, MAX_TILT)
        return spriteTransformation(emote, offset.rotate(turn.conjugate()), size, tilt.toFloat())
    }

    override fun hover(on: Boolean) = grow(if (on && clickable) HOVER_GROWTH else 1f)

    override fun remove() {
        super.remove()
        stamp?.remove()
        stamp = null
    }
}
