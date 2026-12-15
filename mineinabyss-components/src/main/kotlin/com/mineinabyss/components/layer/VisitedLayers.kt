package com.mineinabyss.components.layer

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * @property layers Layer ids, renaming a layer in config orphans its entries
 * @property revealed Layers whose fog reveal the player has already watched on the guidebook map
 */
@Serializable
@SerialName("mineinabyss:visited_layers")
data class VisitedLayers(
    val layers: Set<String> = emptySet(),
    val revealed: Set<String> = emptySet(),
)
