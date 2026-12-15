package com.mineinabyss.features.overlay

import com.mineinabyss.idofront.spawning.spawn
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Color
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.util.Transformation
import org.joml.Vector3f

interface PlaneElement {
    val x: Double
    val y: Double
    val width: Double
    val height: Double
    val label: String? get() = null
    val onClick: (() -> Unit)? get() = null
    val clickable get() = onClick != null
    val hitBox get() = Box(x, y, width, height)
    val bottom get() = y + height

    val key: String

    fun contains(cx: Float, cy: Float) = hitBox.contains(cx, cy)
    fun spawn(player: Player, view: PlaneView)
    fun adopt(old: PlaneElement, view: PlaneView): Boolean
    fun hover(on: Boolean) {}
    fun remove()
}

/** The interpolation delay is always resent, which makes the client replay its last transformation change */
private fun Display.rescale(scale: Float, translation: Vector3f? = null) {
    val current = transformation
    val moved = translation ?: current.translation
    if (current.scale == Vector3f(scale) && current.translation == moved) return
    interpolationDelay = 0
    transformation = Transformation(moved, current.leftRotation, Vector3f(scale), current.rightRotation)
}

/** @property scaleWithDepth Grows the text with its depth so it keeps its on-screen size */
class OverlayElement(
    override val x: Double,
    override val y: Double,
    override val width: Double,
    override val height: Double,
    val text: Component,
    val scale: Float,
    val lineWidth: Int = 200,
    val alignment: TextDisplay.TextAlignment = TextDisplay.TextAlignment.CENTER,
    override val label: String? = null,
    val glyphHeight: Int = 8,
    val ascent: Int = 7,
    val highlighted: Boolean = false,
    val visualW: Double = width,
    val depth: Double = PlaneLayout.PLANE_DISTANCE,
    val scaleWithDepth: Boolean = false,
    val background: Color = Color.fromARGB(0, 0, 0, 0),
    hit: Box? = null,
    id: String? = null,
    override val onClick: (() -> Unit)? = null,
) : PlaneElement {
    override val hitBox = hit ?: super.hitBox
    override val key = id?.let { "text:$it" } ?: "text:${PlainTextComponentSerializer.plainText().serialize(text)}:$scale:$alignment:$lineWidth:$highlighted:${background.asARGB()}:$label"
    private var display: TextDisplay? = null
    private var view: PlaneView? = null
    private val baseScale get() = (view?.scale(scale) ?: scale) * (if (highlighted) Overlays.config.highlightGrowth else 1f) *
        (if (scaleWithDepth) (depth / PlaneLayout.PLANE_DISTANCE).toFloat() else 1f)

    private fun origin(view: PlaneView) =
        view.at(x + visualW / 2, y + height + view.layout.glyphRow(ascent, glyphHeight, scale), depth)

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        val previous = old as? OverlayElement ?: return false
        this.view = view
        display = previous.display?.takeIf { it.isValid }?.apply {
            teleport(origin(view))
            text(this@OverlayElement.text)
            lineWidth = this@OverlayElement.lineWidth
            alignment = this@OverlayElement.alignment
            backgroundColor = background
            rescale(baseScale)
        } ?: return false
        previous.display = null
        return true
    }

    override fun spawn(player: Player, view: PlaneView) {
        this.view = view
        val element = this
        display = origin(view).spawn<TextDisplay> {
            text(element.text)
            lineWidth = element.lineWidth
            alignment = element.alignment
            isShadowed = false
            isSeeThrough = false
            isDefaultBackground = false
            backgroundColor = background
            billboard = Display.Billboard.CENTER
            brightness = Display.Brightness(15, 15)
            interpolationDuration = 2
            // Moving in step with the rescale keeps the on-screen size constant while the depth changes
            if (scaleWithDepth) teleportDuration = 2
            isPersistent = false
            isVisibleByDefault = false
            rescale(baseScale)
        }.shownTo(player)
    }

    override fun hover(on: Boolean) {
        display?.rescale(if (on) baseScale * Overlays.config.hoverGrowth else baseScale)
    }

    fun grow(factor: Float) = display?.run {
        val drop = (factor - 1f) * MinecraftFont.LINE_HEIGHT / 2f * PlaneLayout.TEXT_PIXEL.toFloat() * baseScale
        rescale(baseScale * factor, translation = Vector3f(0f, -drop, 0f))
    }

    override fun remove() {
        display?.remove()
        display = null
    }
}
