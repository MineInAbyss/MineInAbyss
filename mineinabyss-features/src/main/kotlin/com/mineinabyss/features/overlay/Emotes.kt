package com.mineinabyss.features.overlay

import com.mineinabyss.emojy.config.Emote
import com.mineinabyss.emojy.emojy
import com.mineinabyss.idofront.font.Space
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Bukkit
import java.awt.Rectangle
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt

object Emotes {
    /**
     * The opaque part of a glyph in text pixels from its top left
     * @property textureWidth Width with the transparent edges
     */
    data class Bounds(val left: Double, val top: Double, val right: Double, val bottom: Double, val textureWidth: Double)

    private val bounds = mutableMapOf<Emote, Bounds>()
    private var textures = emptyMap<String, File>()
    private var measured: Array<Emote>? = null

    fun find(id: String): Emote? = emojy.emotes.firstOrNull { it.id == id }

    fun get(id: String): Emote = find(id) ?: error("Emojy has no emote named $id")

    fun component(emote: Emote, color: TextColor? = null): Component {
        val component = if (emote.bitmapWidth > 1) joined(emote) else emote.formattedComponent(insert = false)
        return if (color == null) component else component.color(color)
    }

    /** Takes out the pixel the client leaves after every column */
    private fun joined(emote: Emote) = Component.join(
        JoinConfiguration.separator(Component.text(Space.of(-1))),
        emote.unicodes.single().map { Component.text(it).font(emote.font) },
    ).color(NamedTextColor.WHITE)

    // The client trims transparent columns off the right of a bitmap glyph
    fun width(emote: Emote): Int = bounds(emote).right.roundToInt()

    fun bounds(emote: Emote): Bounds {
        // Emojy builds a new list on every reload, and an emote with a changed texture still equals its old self
        val loaded = emojy.emotes
        if (loaded !== measured) {
            bounds.clear()
            textures = findTextures()
            measured = loaded
        }
        return bounds.getOrPut(emote) { measure(emote) }
    }

    private fun measure(emote: Emote): Bounds {
        val height = emote.height.toDouble()
        val image = textures[emote.fileName]?.let(ImageIO::read) ?: return Bounds(0.0, 0.0, height, height, height)
        val px = height / image.height
        val width = image.width * px
        val opaque = image.opaquePart() ?: return Bounds(0.0, 0.0, height, height, width)
        return Bounds(opaque.x * px, opaque.y * px, opaque.maxX * px, opaque.maxY * px, width)
    }

    private fun BufferedImage.opaquePart(): Rectangle? {
        val pixels = getRGB(0, 0, width, height, null, 0, width)
        val opaque = pixels.indices.filter { pixels[it] ushr 24 != 0 }.ifEmpty { return null }
        val left = opaque.minOf { it % width }
        val top = opaque.first() / width
        return Rectangle(left, top, opaque.maxOf { it % width } + 1 - left, opaque.last() / width + 1 - top)
    }

    fun file(emote: Emote) = findTextures()[emote.fileName]

    private val Emote.fileName get() = texture.value().substringAfterLast('/')

    // Emojy finds a texture by its file name anywhere in its emotes folder
    private fun findTextures() = Bukkit.getPluginManager().getPlugin("Emojy")?.dataFolder?.resolve("emotes")
        ?.walkTopDown()?.filter { it.isFile }?.associateBy { it.name }.orEmpty()
}

/**
 * @param anchorX Which point of the emote sits on x, from 0 at its left edge to 1 at its right
 * @param anchorY Which point of the emote sits on y, from 0 at its top edge to 1 at its bottom
 * @param hitArt Leaves the transparent edges out of the hit box
 */
fun PlaneLayout.emoteElement(
    emote: Emote,
    scale: Float,
    x: Double,
    y: Double,
    anchorX: Double = 0.0,
    anchorY: Double = 0.0,
    color: TextColor? = null,
    label: String? = null,
    tooltip: (() -> List<Component>)? = null,
    depth: Double = PlaneLayout.PLANE_DISTANCE,
    scaleWithDepth: Boolean = false,
    hitArt: Boolean = false,
    hit: Box? = null,
    growsOnHover: Boolean = true,
    id: String? = null,
    onClick: (() -> Unit)? = null,
): OverlayElement {
    val w = textWidth(Emotes.width(emote), scale)
    val h = textHeight(emote.height, scale)
    val left = x - w * anchorX
    val top = y - h * anchorY
    val hitBox = if (hitArt) Emotes.bounds(emote).let {
        Box(left + textWidth(it.left, scale), top + textHeight(it.top, scale), textWidth(it.right - it.left, scale), textHeight(it.bottom - it.top, scale))
    } else hit
    return OverlayElement(
        left, top, w, h, Emotes.component(emote, color), scale,
        label = label,
        glyphHeight = emote.height,
        ascent = emote.ascent,
        depth = depth,
        scaleWithDepth = scaleWithDepth,
        hit = hitBox,
        growsOnHover = growsOnHover,
        id = id,
        tooltip = tooltip,
        onClick = onClick,
    )
}
