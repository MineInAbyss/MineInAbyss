package com.mineinabyss.features.respawn

import com.mineinabyss.features.hubstorage.isInHub
import com.mineinabyss.features.tools.depthmeter.getAbyssDepth
import com.mineinabyss.geary.papermc.tracking.entities.toGeary
import com.mineinabyss.geary.papermc.tracking.entities.toGearyOrNull
import com.mineinabyss.geary.serialization.setPersisting
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import java.util.*

class RespawnListener(private val config: RespawnConfig) : Listener {
    private val lastDepths = mutableMapOf<UUID, Int>()

    fun tick() = Bukkit.getOnlinePlayers().forEach { it.updateCheckpoint() }

    // Bonfire teleports players with a valid bonfire away from here afterward, so this also covers destroyed bonfires
    @EventHandler
    fun PlayerRespawnEvent.onRespawn() {
        if (respawnReason != PlayerRespawnEvent.RespawnReason.DEATH || isBedSpawn || isAnchorSpawn) return
        // The player is still where they died here
        if (player.isInHub()) return

        player.updateCheckpoint()
        val checkpoint = player.toGeary().get<RespawnCheckpoint>() ?: return
        respawnLocation = config.byId[checkpoint.id]?.location ?: return
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() {
        lastDepths -= player.uniqueId
    }

    private fun Player.updateCheckpoint() {
        val gearyPlayer = toGearyOrNull() ?: return
        val depth = location.getAbyssDepth() ?: return
        val lastDepth = lastDepths.put(uniqueId, depth)?.takeUnless(depth::equals) ?: return

        val crossed = config.respawns.filter { (lastDepth < it.depth) != (depth < it.depth) }
        val entry = (if (depth > lastDepth) crossed.maxByOrNull { it.depth } else crossed.minByOrNull { it.depth }) ?: return
        if (gearyPlayer.get<RespawnCheckpoint>()?.id != entry.id) gearyPlayer.setPersisting(RespawnCheckpoint(entry.id))
    }
}
