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
import org.bukkit.entity.Player

/** Halfway between the text and the back of the page, [REACH] to either side stays clear of both */
private const val DEPTH = 2.5
private const val REACH = 0.6

class MobModelElement(
    private val area: Box,
    private val mob: MobModel,
    private val blueprint: ModelBlueprint,
    private var turn: Float,
    override val onClick: () -> Unit,
) : TurnableElement {
    override val key = "model:${blueprint.name}"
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

    private val scale
        get() = view.run {
            val zoom = fit * DEPTH / PlaneLayout.PLANE_DISTANCE
            minOf(
                area.w * layout.pageWidthBlocks * zoom / mob.width,
                area.h * layout.pageHeightBlocks * zoom / mob.height,
                2 * REACH * fit / mob.width,
            )
        }

    private val root
        get() = view.at(x + width / 2, y + height / 2, DEPTH).apply {
            direction = view.eye.toVector().subtract(toVector()).setY(0)
            yaw += turn
            pitch = 0f
            y -= (mob.base + mob.height / 2) * scale
        }

    override fun spawn(player: Player, view: PlaneView) {
        this.view = view
        model = runCatching { MenuModel(player, blueprint, root, scale, mob.hidden, mob.animation) }
            .onFailure { abyss.logger.w("Guidebook model ${blueprint.name} failed to spawn: $it") }
            .getOrNull()
    }

    override fun adopt(old: PlaneElement, view: PlaneView): Boolean {
        val previous = old as? MobModelElement ?: return false
        this.view = view
        model = previous.model?.takeIf { it.isValid } ?: return false
        previous.model = null
        previous.gliding?.cancel()
        onGlide()
        return true
    }

    override fun rotate(degrees: Float) {
        turn += degrees
        model?.place(root)
    }

    override fun follow(glide: Glide, window: Box) {
        this.glide = glide
        this.window = window
    }

    override fun onGlide() {
        gliding?.cancel()
        model?.place(root)
        gliding = abyss.launch {
            while ((glide?.remaining ?: 0) > 0) {
                delay(1.ticks)
                model?.place(root)
            }
        }
    }

    override fun remove() {
        gliding?.cancel()
        model?.remove()
        model = null
    }
}
