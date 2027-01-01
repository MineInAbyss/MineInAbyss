package com.mineinabyss.features.guidebook

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.ticks
import com.mineinabyss.features.abyss
import com.mineinabyss.features.goals.goalListener.killFactIds
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.helpers.editMobRecord
import com.mineinabyss.features.overlay.Overlays
import com.mineinabyss.idofront.nms.aliases.toNMS
import com.ticxo.modelengine.api.nms.entity.HitboxEntity
import kotlinx.coroutines.delay
import org.bukkit.GameMode
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.UUID

private const val RANGE = 20.0
private const val SCAN_TICKS = 20

/** About 45 degrees to either side */
private const val VIEW_COSINE = 0.7

class MobSightings(private val content: GuideContent) : Listener {
    private val countedMobs = mutableMapOf<UUID, MutableSet<UUID>>()

    private val scanning = abyss.launch {
        while (true) {
            val players = abyss.server.onlinePlayers.toList()
            // Spread over the second, so a full server does not scan for everyone in one tick
            for (tick in 0 until SCAN_TICKS) {
                for (i in tick until players.size step SCAN_TICKS) scan(players[i])
                delay(1.ticks)
            }
        }
    }

    fun stop() = scanning.cancel()

    private fun scan(player: Player) {
        // An open menu steers the cursor with the player's look
        if (!player.isOnline || player.isDead || player.gameMode == GameMode.SPECTATOR || Overlays.session(player) != null) return

        val counted = countedBy(player)
        for (entity in player.location.getNearbyLivingEntities(RANGE) { it.uniqueId !in counted && !it.isHitbox }) {
            if (!player.isFacing(entity)) continue
            val mob = content.mobOf(entity.killFactIds()) ?: continue
            if (!player.canSee(entity) || !player.hasLineOfSight(entity)) continue

            counted += entity.uniqueId
            player.editMobRecord(mob.id) { copy(seen = seen + 1) }
        }
    }

    private fun countedBy(player: Player) = countedMobs.getOrPut(player.uniqueId, ::mutableSetOf)

    /** MythicMobs takes the extra hitboxes of a ModelEngine mob for the mob itself */
    private val LivingEntity.isHitbox get() = abyss.isModelEngineEnabled && toNMS() is HitboxEntity

    private fun Player.isFacing(entity: LivingEntity): Boolean {
        val eye = eyeLocation
        val offset = entity.boundingBox.center.subtract(eye.toVector())
        return offset.dot(eye.direction) > offset.length() * VIEW_COSINE
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun EntityDeathEvent.onKill() {
        val killer = entity.killer ?: return
        val mob = content.mobOf(entity.killFactIds()) ?: return
        val isNew = countedBy(killer).add(entity.uniqueId)
        killer.editMobRecord(mob.id) { copy(seen = if (isNew) seen + 1 else seen, kills = kills + 1) }
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() {
        countedMobs -= player.uniqueId
    }
}
