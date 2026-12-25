package com.mineinabyss.features.guidebook

import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.deeperworld.event.PlayerAscendEvent
import com.mineinabyss.deeperworld.event.PlayerDescendEvent
import com.mineinabyss.deeperworld.sections.section
import com.mineinabyss.features.guidebook.config.ProfileConfig
import com.mineinabyss.features.guidebook.overlay.OverlayBook
import com.mineinabyss.idofront.textcomponents.miniMsg
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent

class GuideBookListener(private val overlayBook: OverlayBook, private val profile: ProfileConfig) : Listener {
    @EventHandler
    fun PlayerJoinEvent.onJoin() {
        if (profile.welcomeMessage.isEmpty() || player.playerDataOrNull?.showWelcomeMessage == false) return
        player.sendMessage(profile.welcomeMessage.miniMsg())
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() {
        overlayBook.clearMarks(player)
    }

    /** The client draws waypoints at their coordinates in whatever world it is in */
    @EventHandler
    fun PlayerChangedWorldEvent.onChangeWorld() {
        overlayBook.clearMarks(player)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerAscendEvent.onAscend() = overlayBook.enterSection(player, toSection.key)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerDescendEvent.onDescend() = overlayBook.enterSection(player, toSection.key)

    /** Gondolas and warps move between sections without a section change */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerTeleportEvent.onTeleport() = overlayBook.enterSection(player, to.section?.key)

    @EventHandler
    fun PlayerPostRespawnEvent.onRespawn() = overlayBook.enterSection(player, respawnedLocation.section?.key)
}
