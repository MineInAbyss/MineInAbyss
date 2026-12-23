package com.mineinabyss.features.achievements.menu.rig

import com.mineinabyss.features.custom_hud.hudHolder
import com.mineinabyss.features.custom_hud.mythicHud
import org.bukkit.Bukkit
import org.bukkit.entity.Player


fun hideCustomHud(player: Player): (() -> Unit)? {
    if (!Bukkit.getPluginManager().isPluginEnabled("MythicHUD")) return null
    val holder = player.hudHolder ?: return null
    val active = mythicHud.layouts().layouts.filter { holder.getActiveLayout(it.key).isPresent }
    if (active.isEmpty()) return null
    active.forEach(holder::removeLayout)
    holder.send()
    return {
        if (player.isOnline) {
            active.forEach(holder::addLayout)
            holder.send()
        }
    }
}
