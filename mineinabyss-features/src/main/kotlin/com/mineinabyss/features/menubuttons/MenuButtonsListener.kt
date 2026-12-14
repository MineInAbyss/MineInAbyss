package com.mineinabyss.features.menubuttons

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.ticks
import com.mineinabyss.features.abyss
import kotlinx.coroutines.delay
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerGameModeChangeEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

class MenuButtonsListener(private val buttons: MenuButtons, private val packets: MenuButtonsPackets) : Listener {
    @EventHandler
    fun PlayerJoinEvent.sendButtons() = buttons.resend(player)

    @EventHandler
    fun PlayerQuitEvent.forgetClicks() = packets.forget(player)

    // The event fires before the game mode is set
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerGameModeChangeEvent.resendButtons() {
        abyss.launch {
            delay(1.ticks)
            if (player.isOnline) buttons.resend(player)
        }
    }
}
