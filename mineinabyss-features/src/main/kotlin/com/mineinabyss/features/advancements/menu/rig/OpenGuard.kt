package com.mineinabyss.features.advancements.menu.rig

import org.bukkit.GameMode
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player


fun openBlockedReason(player: Player): String? {
    val safeFall = player.getAttribute(Attribute.SAFE_FALL_DISTANCE)?.value ?: 3.0
    return when {
        player.gameMode == GameMode.SPECTATOR -> "You can't open this while spectating"
        player.isInsideVehicle -> "You can't open this while riding"
        player.isSleeping -> "You can't open this while sleeping"
        player.isGliding -> "You can't open this while gliding"
        player.fallDistance > safeFall -> "You can't open this while falling"
        else -> null
    }
}
