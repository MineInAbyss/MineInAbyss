package com.mineinabyss.features.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.ticks
import com.mineinabyss.features.abyss
import kotlinx.coroutines.delay
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.util.Transformation
import org.joml.Vector2f
import org.joml.Vector3f

internal const val TRANSFORM_TICKS = 2

/**
 * The interpolation delay is always resent, which makes the client replay its last transformation change
 * @param ticks 0 also cuts off a change the client has not finished
 */
internal fun Display.moveTo(target: Transformation, ticks: Int) {
    if (ticks > 0 && transformation == target) return
    interpolationDuration = ticks
    interpolationDelay = 0
    transformation = target
}

/**
 * In page units
 * @property x Centre, as is y
 * @property depth Elements in front of each other need different depths, their on-screen size stays the same
 */
data class Placement(val x: Double, val y: Double, val width: Double, val height: Double, val depth: Double = PlaneLayout.PLANE_DISTANCE)

/**
 * Keeps its display while it scrolls, so a screen can hold on to it and return it from every build.
 * It has one display, so the mirror needs its own
 * @param key Has to differ between subclasses
 */
abstract class RetainedElement<D : Display>(
    final override val key: String,
    private val placement: Placement,
) : PlaneElement {
    override val width get() = placement.width
    override val height get() = placement.height
    override val x get() = placement.x - width / 2
    override val y get() = placement.y - (glide?.current ?: 0.0) - height / 2
    override val hitBox get() = super.hitBox.clippedTo(window)

    private var glide: Glide? = null
    private var window: Box? = null
    private var growth = 1f
    private var display: D? = null
    private var view: PlaneView? = null

    /** The client shows a new display at its last transformation, so one that joins a glide waits a tick before it moves on */
    private var joining = false

    protected abstract fun create(at: Location, player: Player, configure: D.() -> Unit): D

    /** Shows this element in the display of the one it replaces */
    protected abstract fun redraw(display: D)

    /**
     * The display is at the centre of the page and faces the eye. All in blocks
     * @param eye Distance from the display to the eye
     */
    protected abstract fun transformation(at: Vector3f, size: Vector2f, eye: Float): Transformation

    private fun transformation(view: PlaneView, scroll: Double = glide?.target ?: 0.0): Transformation {
        val zoom = view.fit * placement.depth / PlaneLayout.PLANE_DISTANCE
        val pageW = view.layout.pageWidthBlocks * zoom
        val pageH = view.layout.pageHeightBlocks * zoom
        return transformation(
            Vector3f(
                ((placement.x - 0.5) * pageW).toFloat(),
                ((0.5 - placement.y + scroll) * pageH).toFloat(),
                ((PlaneLayout.PLANE_DISTANCE - placement.depth) * view.fit).toFloat(),
            ),
            Vector2f((width * pageW * growth).toFloat(), (height * pageH * growth).toFloat()),
            (PlaneLayout.PLANE_DISTANCE * view.fit).toFloat(),
        )
    }

    override fun follow(glide: Glide, window: Box) {
        this.glide = glide
        this.window = window
        onGlide()
    }

    override fun onGlide() = transform()

    private fun transform(ticks: Int = glide.changeTicks) {
        val view = view ?: return
        if (joining) display?.moveTo(transformation(view, glide?.next ?: 0.0), 0) else display?.moveTo(transformation(view), ticks)
    }

    override fun spawn(player: Player, view: PlaneView) {
        this.view = view
        display = create(view.at(0.5, 0.5).apply { direction = view.eye.direction.multiply(-1) }, player) {
            billboard = Display.Billboard.FIXED
            transformation = transformation(view, glide?.next ?: 0.0)
        }
        if ((glide?.remaining ?: 0) == 0) return

        joining = true
        abyss.launch {
            delay(1.ticks)
            joining = false
            transform()
        }
    }

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        @Suppress("UNCHECKED_CAST")
        val previous = old as? RetainedElement<D> ?: return false
        display = previous.display?.takeIf { it.isValid }?.also(::redraw) ?: return false
        previous.display = null
        this.view = view
        transform(glide?.remaining ?: TRANSFORM_TICKS)
        return true
    }

    override fun hover(on: Boolean) {
        growth = if (on) HOVER_GROWTH else 1f
        transform()
    }

    override fun remove() {
        display?.remove()
        display = null
    }
}
