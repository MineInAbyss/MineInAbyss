package com.mineinabyss.features.helpers

import com.mineinabyss.idofront.entities.toOfflinePlayer
import com.mineinabyss.idofront.entities.toPlayer
import java.util.*

// An offline player's name is read from their data file on every call, and a menu asks for each name many times per redraw
private val knownNames = mutableMapOf<UUID, String>()

fun cachedPlayerName(uuid: UUID): String? =
    uuid.toPlayer()?.name ?: knownNames[uuid] ?: uuid.toOfflinePlayer().name?.also { knownNames[uuid] = it }

fun playerName(uuid: UUID): String = cachedPlayerName(uuid) ?: uuid.toString().take(8)
