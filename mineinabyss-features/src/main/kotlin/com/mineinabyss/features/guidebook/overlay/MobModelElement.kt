package com.mineinabyss.features.guidebook.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.ticks
import com.mineinabyss.features.abyss
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Glide
import com.mineinabyss.features.overlay.MenuModel
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.PlaneLayout
import com.mineinabyss.features.overlay.PlaneView
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.bukkit.Color
import org.bukkit.entity.Player

/** Halfway between the text and the back of the page. [FIGURE_REACH] stays clear of the back, but a wide mob comes out past the text */
private const val FIGURE_DEPTH = 2.5
private const val FIGURE_REACH = 0.6

class MobFigure(area: Box, creature: Creature, turn: Float, override val onClick: () -> Unit) :
    MobModelElement(area, creature, turn, FIGURE_DEPTH, FIGURE_REACH), TurnableElement {
    override val key = "model:${creature.blueprint.name}"

    override fun rotate(degrees: Float) {
        turn += degrees
        place()
    }
}

/** @param reach How far it may come out to either side of its depth, in blocks */
abstract class MobModelElement(
    private val area: Box,
    creature: Creature,
    protected var turn: Float,
    private val depth: Double,
    private val reach: Double,
    private val tint: Color? = null,
) : PlaneElement {
    override val x get() = area.x
    override val y get() = area.y - (glide?.current ?: 0.0)
    override val width get() = area.w
    override val height get() = area.h
    override val hitBox get() = super.hitBox.clippedTo(window)

    private val shape = creature.mob.model
    private val blueprint = creature.blueprint
    protected lateinit var view: PlaneView
        private set
    protected var model: MenuModel? = null
        private set
    private var glide: Glide? = null
    private var window: Box? = null
    private var gliding: Job? = null
    private var growth = 1f

    private val restingScale
        get() = view.run {
            val zoom = fit * depth / PlaneLayout.PLANE_DISTANCE
            minOf(
                area.w * layout.pageWidthBlocks * zoom / shape.width,
                area.h * layout.pageHeightBlocks * zoom / shape.height,
                2 * reach * fit / shape.width,
            )
        }
    private val scale get() = restingScale * growth
    private val eyeHeight get() = blueprint.mainHitbox.eyeHeight * restingScale

    private val root
        get() = view.at(x + width / 2, y + height / 2, depth).turnedFrom(view.eye, turn).apply {
            // It grows around its eye height, so what it carries stays in place
            y -= (shape.base + shape.height / 2) * restingScale + eyeHeight * (growth - 1)
        }

    /** Where the client puts what the model carries */
    protected val anchor get() = root.add(0.0, eyeHeight * growth, 0.0)

    override fun spawn(player: Player, view: PlaneView) {
        this.view = view
        model = runCatching { MenuModel(player, blueprint, root, scale, shape.hidden, shape.animation, tint) }
            .onFailure { abyss.logger.w("Guidebook model ${blueprint.name} failed to spawn: $it") }
            .getOrNull()
        onGlide()
    }

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        val previous = old as? MobModelElement ?: return false
        this.view = view
        model = previous.model?.takeIf { it.isValid } ?: return false
        previous.model = null
        previous.gliding?.cancel()
        model?.resize(scale)
        onGlide()
        return true
    }

    protected fun place() {
        model?.place(root)
    }

    protected fun grow(factor: Float) {
        if (factor == growth) return

        growth = factor
        model?.resize(scale)
        place()
    }

    override fun follow(glide: Glide, window: Box) {
        this.glide = glide
        this.window = window
    }

    override fun onGlide() {
        gliding?.cancel()
        place()
        gliding = abyss.launch {
            while ((glide?.remaining ?: 0) > 0) {
                delay(1.ticks)
                place()
            }
            // Moved together with the last step, what the model carries could get there before it
            delay(2.ticks)
            settle()
        }
    }

    protected open fun settle() {}

    override fun remove() {
        gliding?.cancel()
        model?.remove()
        model = null
    }
}
