package com.mineinabyss.features.guidebook

import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.features.guidebook.config.ProfileConfig
import com.mineinabyss.features.guidebook.overlay.OverlayBook
import com.mineinabyss.idofront.textcomponents.miniMsg
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent

class GuideBookListener(private val overlayBook: OverlayBook, private val profile: ProfileConfig) : Listener {
    @EventHandler
    fun PlayerJoinEvent.onJoin() {
        if (profile.welcomeMessage.isEmpty() || player.playerDataOrNull?.showWelcomeMessage == false) return
        player.sendMessage(profile.welcomeMessage.miniMsg())
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() {
        overlayBook.clearWaypoints(player)
    }

    /** The client draws waypoints at their coordinates in whatever world it is in */
    @EventHandler
    fun PlayerChangedWorldEvent.onChangeWorld() {
        overlayBook.clearWaypoints(player)
    }
}
