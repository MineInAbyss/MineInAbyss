package com.mineinabyss.features.overlay

import com.mineinabyss.idofront.textcomponents.miniMsg
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.Color
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.util.Transformation
import org.joml.Quaternionf
import org.joml.Vector3f

internal const val HOVER_GROWTH = 1.1f

interface PlaneElement {
    val x: Double
    val y: Double
    val width: Double
    val height: Double

    /** A tooltip of one line */
    val label: String? get() = null
    val tooltip: (() -> List<Component>)? get() = label?.let { { listOf(it.miniMsg()) } }
    val onClick: (() -> Unit)? get() = null
    val clickable get() = onClick != null

    /** Only gets the cursor where no other element is */
    val backdrop get() = false
    val hitBox get() = Box(x, y, width, height)
    val bottom get() = y + height

    val key: String

    fun contains(cx: Float, cy: Float) = hitBox.contains(cx, cy)
    fun spawn(player: Player, view: PlaneView)
    fun adopt(old: PlaneElement, view: PlaneView): Boolean
    fun hover(on: Boolean) {}
    fun remove()

    /**
     * Moves the element up with the glide from now on
     * @param window Part of the page the shader shows it in, the hit box ends there
     */
    fun follow(glide: Glide, window: Box) {}

    /** Called when the glide got a new target */
    fun onGlide() {}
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
    val visualW: Double = width,
    val depth: Double = PlaneLayout.PLANE_DISTANCE,
    val scaleWithDepth: Boolean = false,
    val background: Color = TRANSPARENT,
    hit: Box? = null,
    private val growsOnHover: Boolean = true,
    id: String? = null,
    tooltip: (() -> List<Component>)? = null,
    override val onClick: (() -> Unit)? = null,
) : PlaneElement {
    override val tooltip = tooltip ?: super.tooltip
    private val area = hit ?: super.hitBox
    override val hitBox get() = area.copy(x = area.x + scrollX * scrolled, y = area.y + scrollY * scrolled).clippedTo(window)
    override val key = id?.let { "text:$it" } ?: "text:${PlainTextComponentSerializer.plainText().serialize(text)}:$scale:$alignment:$lineWidth:${background.asARGB()}:$label"
    private var display: TextDisplay? = null
    private var view: PlaneView? = null
    private var glide: Glide? = null
    private var scrollX = 0.0
    private var scrollY = 0.0
    private var window: Box? = null
    private var growth = 1f
    private var drop = 0f
    private val scrolled get() = glide?.current ?: 0.0
    private val baseScale get() = (view?.scale(scale) ?: scale) * (if (scaleWithDepth) (depth / PlaneLayout.PLANE_DISTANCE).toFloat() else 1f)

    private fun origin(view: PlaneView) =
        view.at(x + visualW / 2, y + height + view.layout.glyphRow(ascent, glyphHeight, scale), depth)

    override fun follow(glide: Glide, window: Box) {
        slide(glide, 0.0, -1.0)
        this.window = window
    }

    /** @param dx Page widths the element moves by per unit of the glide, [dy] page heights */
    fun slide(glide: Glide, dx: Double, dy: Double) = apply {
        this.glide = glide
        scrollX = dx
        scrollY = dy
    }

    private fun transformation(view: PlaneView): Transformation {
        val offset = (glide?.target ?: 0.0) * view.fit * depth / PlaneLayout.PLANE_DISTANCE
        val translation = Vector3f(
            (scrollX * offset * view.layout.pageWidthBlocks).toFloat(),
            (-scrollY * offset * view.layout.pageHeightBlocks).toFloat() - drop,
            0f,
        )
        return Transformation(translation, Quaternionf(), Vector3f(baseScale * growth), Quaternionf())
    }

    private fun transform(ticks: Int = glide.changeTicks) {
        display?.moveTo(transformation(view ?: return), ticks)
    }

    override fun onGlide() = transform()

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        val previous = old as? OverlayElement ?: return false
        this.view = view
        display = previous.display?.takeIf { it.isValid }?.also {
            it.teleport(origin(view))
            it.text(text)
            style(it)
        } ?: return false
        previous.display = null
        transform(glide?.remaining ?: TRANSFORM_TICKS)
        return true
    }

    override fun spawn(player: Player, view: PlaneView) {
        this.view = view
        display = origin(view).spawnText(player, text) {
            style(this)
            // Moving in step with the rescale keeps the on-screen size constant while the depth changes
            if (scaleWithDepth) teleportDuration = TRANSFORM_TICKS
            transformation = transformation(view)
        }
    }

    private fun style(display: TextDisplay) {
        display.lineWidth = lineWidth
        display.alignment = alignment
        display.backgroundColor = background
    }

    override fun hover(on: Boolean) {
        growth = if (on && growsOnHover) HOVER_GROWTH else 1f
        transform()
    }

    fun grow(factor: Float) {
        growth = factor
        drop = (factor - 1f) * MinecraftFont.LINE_HEIGHT / 2f * PlaneLayout.TEXT_PIXEL.toFloat() * baseScale
        transform()
    }

    override fun remove() {
        display?.remove()
        display = null
    }
}
