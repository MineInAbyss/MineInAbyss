package com.mineinabyss.features.tutorial

import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent
import com.mineinabyss.deeperworld.datastructures.CubePoint
import com.mineinabyss.features.goals.PlayerGearyActionEvent
import com.mineinabyss.features.hubstorage.isInHub
import io.papermc.paper.event.packet.PlayerChunkLoadEvent
import io.papermc.paper.event.player.AsyncPlayerSpawnLocationEvent
import org.bukkit.World
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.world.ChunkLoadEvent

private const val COMPLETE_ACTION = "tutorial_complete"

class TutorialListener(
    val tutorial: TutorialContext,
) : Listener {
    private val World.instances get() = tutorial.instances?.takeIf { it.tutorialWorld == this }

    @EventHandler
    fun AsyncPlayerSpawnLocationEvent.onSpawn() {
        val original = spawnLocation.world.instances?.toOriginal(spawnLocation) ?: tutorial.firstJoinLocation?.takeIf { isNewPlayer } ?: return
        spawnLocation = tutorial.instances?.assign(connection.profile.id!!, original) ?: original
    }

    @EventHandler
    fun PlayerChunkLoadEvent.onChunkLoad() {
        val texts = world.instances?.textsIn(chunk) ?: tutorial.tutorialEntities[chunk.chunkKey]?.filter { it.location.world == world }
        texts?.forEach { it.send(player) }
    }

    // MythicMobs removes the entities of new chunks at HIGHEST when vanilla spawns are disabled
    @EventHandler(priority = EventPriority.MONITOR)
    fun ChunkLoadEvent.onGenerate() {
        if (isNewChunk) world.instances?.spawnEntities(chunk)
    }

    @EventHandler
    fun PlayerMoveEvent.onTutorial() {
        if (!hasExplicitlyChangedBlock()) return
        val location = player.world.instances?.toOriginal(to) ?: to.takeIf { it.isInHub() } ?: return

        when (CubePoint(location.blockX, location.blockY, location.blockZ)) {
            in tutorial.entry.region -> tutorial.enter(player)
            in tutorial.exit.region -> player.teleportAsync(tutorial.exit.target).thenAccept {
                if (it) PlayerGearyActionEvent(player, COMPLETE_ACTION).callEvent()
            }
        }
    }

    // Runs after RespawnListener, which would send players with a checkpoint there
    @EventHandler(priority = EventPriority.HIGH)
    fun PlayerRespawnEvent.onRespawn() {
        val instances = player.world.instances ?: return
        respawnLocation = instances.toCopy(tutorial.entry.target, instances.copyAt(player.location))
    }

    @EventHandler
    fun PlayerChangedWorldEvent.onLeave() {
        from.instances?.leave(player.uniqueId)
    }

    // Unlike PlayerQuitEvent this also covers players who disconnect in the loading screen
    @EventHandler
    fun PlayerConnectionCloseEvent.onDisconnect() {
        tutorial.instances?.leave(playerUniqueId)
    }
}
