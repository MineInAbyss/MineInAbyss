package com.mineinabyss.features.overlay

import com.mineinabyss.emojy.config.Emote
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector2f
import org.joml.Vector3f

/** An emote's whole texture, transparent edges included, stretched over its placement */
open class SpriteElement(
    id: String,
    private val emote: Emote,
    placement: Placement,
    private val color: TextColor? = null,
) : RetainedElement<TextDisplay>("sprite:$id", placement) {
    private val component get() = Emotes.component(emote, color)

    override fun create(at: Location, player: Player, configure: TextDisplay.() -> Unit) = at.spawnText(player, component) {
        lineWidth = Int.MAX_VALUE
        configure()
    }

    override fun redraw(display: TextDisplay) = display.text(component)

    override fun transformation(at: Vector3f, size: Vector2f, eye: Float) = spriteTransformation(emote, at, size)
}

/**
 * Puts the centre of an emote's texture at a spot next to its text display
 * @param tilt In degrees, counterclockwise
 */
internal fun spriteTransformation(emote: Emote, at: Vector3f, size: Vector2f, tilt: Float = 0f): Transformation {
    val textureW = Emotes.bounds(emote).textureWidth
    val scale = Vector3f(
        (size.x / (textureW * PlaneLayout.TEXT_PIXEL)).toFloat(),
        (size.y / (emote.height * PlaneLayout.TEXT_PIXEL)).toFloat(),
        1f,
    )
    // The client centres a line on its advance, which leaves out transparent columns on the right and adds a 1 px gap
    val glyphX = (1 - (Emotes.width(emote) + 1) / 2.0 + textureW / 2) * PlaneLayout.TEXT_PIXEL
    val glyphY = (2 + emote.ascent - emote.height / 2.0) * PlaneLayout.TEXT_PIXEL
    val glyph = Vector3f(glyphX.toFloat(), glyphY.toFloat(), 0f)
    val turn = Quaternionf().rotateZ(Math.toRadians(tilt.toDouble()).toFloat())
    return Transformation(at.sub(glyph.mul(scale).rotate(turn)), turn, scale, Quaternionf())
}
