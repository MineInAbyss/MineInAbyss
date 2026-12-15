package com.mineinabyss.features.custom_hud

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.ticks
import com.mineinabyss.packy.config.packy
import io.lumine.mythichud.api.HudHolder
import io.lumine.mythichud.api.event.HUDLayoutAddEvent
import kotlinx.coroutines.delay
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerResourcePackStatusEvent
import org.bukkit.event.player.PlayerResourcePackStatusEvent.Status

class CustomHudListener(private val feature: CustomHudModule) : Listener {
    @EventHandler
    fun HUDLayoutAddEvent.onAddLayout() {
        if (feature.isSuppressed(player)) isCancelled = true
    }

    @EventHandler
    fun PlayerResourcePackStatusEvent.onResourcepackLoad() {
        if (!player.isOnline) return
        if (status == Status.ACCEPTED || status == Status.DOWNLOADED) return
        packy.launch {
            do {
                delay(1.ticks)
                if (player.isOnline) handleStatusEvent()
            } while (player.isConnected && !player.isOnline)
        }
    }

    private fun PlayerResourcePackStatusEvent.handleStatusEvent() {
        if (status == Status.SUCCESSFULLY_LOADED && feature.customHudEnabled(player)) {
            val hudHolder = player.hudHolder ?: HudHolder(player)
            hudHolder.initialize()
            mythicHud.layouts().defaults.forEach(hudHolder::resetLayout)
            mythicHud.layouts().defaults.forEach(hudHolder::addLayout)
        } else {
            val holder = player.hudHolder ?: return
            mythicHud.layouts().layouts.forEach(holder::removeLayout)
            holder.send()
        }
    }
}
