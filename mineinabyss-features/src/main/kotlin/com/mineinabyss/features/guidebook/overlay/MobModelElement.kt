package com.mineinabyss.features.guidebook.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.ticks
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.MobModel
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Glide
import com.mineinabyss.features.overlay.MenuModel
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.PlaneLayout
import com.mineinabyss.features.overlay.PlaneView
import com.ticxo.modelengine.api.generator.blueprint.ModelBlueprint
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.bukkit.Color
import org.bukkit.entity.Player

/** Halfway between the text and the back of the page, [FIGURE_REACH] to either side stays clear of both */
private const val FIGURE_DEPTH = 2.5
private const val FIGURE_REACH = 0.6

class MobFigure(area: Box, mob: MobModel, blueprint: ModelBlueprint, turn: Float, override val onClick: () -> Unit) :
    MobModelElement(area, mob, blueprint, turn, FIGURE_DEPTH, FIGURE_REACH), TurnableElement {
    override val key = "model:${blueprint.name}"

    override fun rotate(degrees: Float) {
        turn += degrees
        place()
    }
}

/** @param reach How far it may come out to either side of its depth, in blocks */
abstract class MobModelElement(
    private val area: Box,
    private val mob: MobModel,
    private val blueprint: ModelBlueprint,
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

    private lateinit var view: PlaneView
    private var model: MenuModel? = null
    private var glide: Glide? = null
    private var window: Box? = null
    private var gliding: Job? = null
    private var growth = 1f

    private val scale
        get() = view.run {
            val zoom = fit * depth / PlaneLayout.PLANE_DISTANCE
            minOf(
                area.w * layout.pageWidthBlocks * zoom / mob.width,
                area.h * layout.pageHeightBlocks * zoom / mob.height,
                2 * reach * fit / mob.width,
            ) * growth
        }

    private val root
        get() = view.at(x + width / 2, y + height / 2, depth).apply {
            direction = view.eye.toVector().subtract(toVector()).setY(0)
            yaw += turn
            pitch = 0f
            y -= (mob.base + mob.height / 2) * scale
        }

    override fun spawn(player: Player, view: PlaneView) {
        this.view = view
        model = runCatching { MenuModel(player, blueprint, root, scale, mob.hidden, mob.animation, tint) }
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
        }
    }

    override fun remove() {
        gliding?.cancel()
        model?.remove()
        model = null
    }
}
