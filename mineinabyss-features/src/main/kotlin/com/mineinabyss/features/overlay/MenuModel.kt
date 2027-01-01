package com.mineinabyss.features.overlay

import com.mineinabyss.features.abyss
import com.ticxo.modelengine.api.ModelEngineAPI
import com.ticxo.modelengine.api.animation.ModelState
import com.ticxo.modelengine.api.animation.handler.AnimationHandler
import com.ticxo.modelengine.api.entity.Dummy
import com.ticxo.modelengine.api.generator.blueprint.ModelBlueprint
import com.ticxo.modelengine.api.model.bone.BoneBehaviorTypes
import com.ticxo.modelengine.api.model.render.DisplayRenderer
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Entity
import org.bukkit.entity.Player

/** A ModelEngine model that only the viewer gets, without an entity in the world */
class MenuModel(
    viewer: Player,
    blueprint: ModelBlueprint,
    root: Location,
    scale: Double,
    hidden: Set<String>,
    animation: String?,
    tint: Color?,
) {
    private val model = ModelEngineAPI.createActiveModel(blueprint).apply {
        setScale(scale)
        setCanHurt(false)
        tint?.let(::setDefaultTint)
        blockLight = 15
        skyLight = 15
        setAutoRendererInitialization(false)
        // ModelEngine always plays something for idle, so a speed of 0 holds its first frame
        val playing = animation?.takeIf(blueprint.animations::containsKey)
        val speed = if (playing == null) 0.0 else 1.0
        animationHandler.setDefaultProperty(AnimationHandler.DefaultProperty(ModelState.IDLE, playing ?: ModelState.IDLE.string, 0.0, 0.0, speed))
        // Some come with a spawn animation, which would play every time a menu opens
        animationHandler.setDefaultProperty(AnimationHandler.DefaultProperty(ModelState.SPAWN, "", 0.0, 0.0, 0.0))
    }
    private val dummy = Dummy<Unit>().apply {
        // Culling goes by the player's own look, which is steering the cursor
        isDetectingPlayers = false
        syncLocation(root)
        setForceViewing(viewer, true)
        data.setCullExempt(viewer.uniqueId, true)
    }
    private val modeled = ModelEngineAPI.createModeledEntity(dummy).apply {
        addModel(model, false)
        // The bones only exist once the model is added. Sub hitboxes get an entity in the world, which others could hit
        model.bones.values.forEach { it.removeBoneBehavior(BoneBehaviorTypes.SUB_HITBOX) }
        hidden.forEach { model.bones[it]?.isVisible = false }
        model.initializeRenderer()
    }

    /** Makes the client move an entity along with the model. It has to be at the eye height of the blueprint, where the client also puts the model's parts */
    fun carry(entity: Entity) {
        (model.modelRenderer as DisplayRenderer).pivot.passengers.add(entity.entityId)
    }

    val isValid get() = !modeled.isDestroyed

    fun place(root: Location) = dummy.syncLocation(root)

    fun resize(scale: Double) = model.setScale(scale)

    fun remove() {
        runCatching { modeled.destroy() }
        dummy.isRemoved = true
    }

    companion object {
        fun blueprint(id: String): ModelBlueprint? =
            if (abyss.isModelEngineEnabled) runCatching { ModelEngineAPI.getBlueprint(id) }.getOrNull() else null
    }
}
