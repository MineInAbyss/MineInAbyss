package com.mineinabyss.features.patreons

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.UUID
import kotlin.time.Duration.Companion.seconds

// DiscordSRV resyncs roles after join, so a Patreon group removed while offline can still be present on join
private val ROLE_SYNC_DELAY = 30.seconds

class PatreonListener : Listener {
    private val pendingRedeems = mutableMapOf<UUID, Job>()

    fun isAwaitingRoleSync(uuid: UUID) = uuid in pendingRedeems

    @EventHandler
    fun PlayerJoinEvent.syncPatreonPerks() {
        player.migrateLegacyPatreonPrefix()
        player.revokeExpiredPatreonPerks()

        pendingRedeems.remove(player.uniqueId)?.cancel()
        pendingRedeems[player.uniqueId] = abyss.launch {
            delay(ROLE_SYNC_DELAY)
            pendingRedeems.remove(player.uniqueId)
            player.redeemMonthlyPatreonTokens()
        }
    }

    @EventHandler
    fun PlayerQuitEvent.cancelPendingRedeem() {
        pendingRedeems.remove(player.uniqueId)?.cancel()
    }
}
