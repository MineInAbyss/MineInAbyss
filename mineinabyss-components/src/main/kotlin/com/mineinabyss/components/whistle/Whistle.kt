package com.mineinabyss.components.whistle

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Whistle {
    BELL, RED, BLUE, MOON, BLACK, WHITE;

    val id: String get() = name.lowercase()
}

/** @property usesDelverWhistle only matters for white whistles */
@Serializable
@SerialName("mineinabyss:player_whistle")
data class PlayerWhistle(val rank: Whistle, val usesDelverWhistle: Boolean = false)
