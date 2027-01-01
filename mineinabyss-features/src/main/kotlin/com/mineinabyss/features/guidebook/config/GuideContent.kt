package com.mineinabyss.features.guidebook.config

import com.mineinabyss.components.guidebook.MobRecord
import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.visitedLayers
import org.bukkit.entity.Player

enum class Tab { PROFILE, LOCATIONS, BESTIARY, GAMEPLAY }

class Completion(val done: Int, val total: Int) {
    val percent get() = if (total == 0) 0 else done * 100 / total
    val isFull get() = total > 0 && done == total
}

class GuideContent(
    private val style: GuideStyle,
    val profile: ProfileConfig,
    val layers: LayersGuideConfig,
    val bestiary: BestiaryConfig,
    val gameplay: GameplayConfig,
    val locations: LayerLocationsConfig,
) {
    init {
        requireUniqueIds("article", gameplay.articles.map { it.id })
        requireUniqueIds("mob", bestiary.mobs.map { it.id })
        requireUniqueIds("layer", layers.layers.map { it.id })
        val layerIds = layers.layers.mapTo(mutableSetOf()) { it.id }
        bestiary.defaultLayer?.takeIf { it !in layerIds }?.let { abyss.logger.w("Guidebook bestiary defaultLayer $it is not a layer") }
        bestiary.mobs.forEach { mob ->
            mob.layers.filter { it !in layerIds }.forEach { abyss.logger.w("Guidebook mob ${mob.id} lists unknown layer $it") }
        }
    }

    private val mobsByType = bestiary.mobs.flatMap { mob -> mob.types.ifEmpty { listOf("mm:${mob.id}") }.map { it to mob } }.toMap()

    fun mobOf(types: List<String>) = types.firstNotNullOfOrNull(mobsByType::get)
    fun layer(id: String) = layers.layers.firstOrNull { it.id == id } ?: GuideLayer(id, id, style.colors.muted)
    fun mob(id: String) = bestiary.mobs.firstOrNull { it.id == id }

    /** @param layer null for all of them */
    fun completion(records: Map<String, MobRecord>, layer: String? = null): Completion {
        val mobs = bestiary.mobs.filter { layer == null || layer in it.layers }
        return Completion(mobs.count { bestiary.unlocks.areMet(records[it.id]) }, mobs.size)
    }

    fun background(id: String) = profile.backgrounds.entries.firstOrNull { it.id == id }

    fun tabTitle(tab: Tab) = when (tab) {
        Tab.PROFILE -> profile.title
        Tab.LOCATIONS -> layers.title
        Tab.BESTIARY -> bestiary.title
        Tab.GAMEPLAY -> gameplay.title
    }

    fun discovered(player: Player) = discovered(player.visitedLayers)

    fun discovered(visited: Set<String>): Set<String> {
        val deepest = layers.layers.indexOfLast { it.id in visited }
        return layers.layers
            .take(deepest + 1)
            .filterNot { it.secret }
            .mapTo(mutableSetOf()) { it.id }
    }

    fun inDepthOrder(ids: Set<String>) = layers.layers.map { it.id }.filter { it in ids }.joinToString().ifEmpty { "none" }
}
