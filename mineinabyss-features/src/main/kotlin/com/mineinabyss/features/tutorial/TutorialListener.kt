package com.mineinabyss.features.tutorial

import com.mineinabyss.deeperworld.datastructures.CubePoint
import com.mineinabyss.features.hubstorage.isInHub
import io.papermc.paper.event.packet.PlayerChunkLoadEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerMoveEvent

class TutorialListener(
    val tutorial: TutorialContext,
) : Listener {
    @EventHandler
    fun PlayerJoinEvent.onJoin() {
        if (!player.hasPlayedBefore()) tutorial.firstJoinLocation?.let(player::teleportAsync)
    }

    @EventHandler
    fun PlayerChunkLoadEvent.onChunkLoad() {
        tutorial.tutorialEntities[chunk.chunkKey]?.filter { it.location.world == chunk.world }?.forEach { it.send(player) }
    }

    @EventHandler
    fun PlayerMoveEvent.onTutorial() {
        val cubePoint = player.takeIf { hasExplicitlyChangedBlock() && player.isInHub() }?.location?.let { CubePoint(it.blockX, it.blockY, it.blockZ) } ?: return
        when (cubePoint) {
            in tutorial.entry.region -> player.teleport(tutorial.entry.target.toLocation(player.world))
            in tutorial.exit.region -> player.teleport(tutorial.exit.target.toLocation(player.world))
        }
    }
}