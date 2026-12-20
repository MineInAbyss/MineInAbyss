package com.mineinabyss.components.mobs

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * @property style a style from the mob health config, falling back to its default style when not defined there
 * @property scale multiplier on the size picked from the mob's model width, applied after that size is clamped
 */
@Serializable
@SerialName("mineinabyss:mob_health_bar")
data class MobHealthBar(val style: String = "default", val scale: Float = 1f)
