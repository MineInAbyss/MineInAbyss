package com.mineinabyss.components.guidebook

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** @property seen How many different ones, a player who rejoins can count the same one again */
@Serializable
data class MobRecord(val seen: Int = 0, val kills: Int = 0)

/** @property mobs By their id in the bestiary, renaming one there orphans its record */
@Serializable
@SerialName("mineinabyss:bestiary_records")
data class BestiaryRecords(val mobs: Map<String, MobRecord> = emptyMap())
