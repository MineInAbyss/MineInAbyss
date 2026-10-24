package com.mineinabyss.features.locks

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.dependencies.*
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guilds.extensions.GuildMembershipCache
import com.mineinabyss.features.locks.listeners.*
import com.mineinabyss.features.locks.nexo.NexoLockListener
import com.mineinabyss.features.locks.nexo.NexoLockables
import com.mineinabyss.idofront.features.*
import com.mineinabyss.idofront.plugin.Plugins
import com.mineinabyss.idofront.time.ticks
import com.nexomc.customblockdata.CustomBlockData
import kotlinx.coroutines.delay
import org.bukkit.Bukkit
import java.util.*
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

private const val PADLOCK_TICK_INTERVAL = 4

// Bukkit has no way to unregister it again, so a reloaded module must not register a second one
private var cbdListenerRegistered = false

val LocksFeature = module("locks") {
    val config = get<AbyssFeatureConfig>().locks
    require(config.enabled) { "Locks feature is disabled" }
    requirePlugins("Guiy", "Packy")
    require(runCatching { Class.forName("com.mineinabyss.cartridge.event.ChestConnectEvent") }.isSuccess) {
        "Locks need a Cartridge build with its chest, comparator and hopper events"
    }

    val nexo = if (Plugins.isEnabled("Nexo")) NexoLockables() else null
    val yaml = Yaml(configuration = YamlConfiguration(strictMode = false, breakScalarsAt = Int.MAX_VALUE))
    val messages by singleConfig<LockMessages>("locks/messages.yml") {
        default = LockMessages()
        format = yaml
    }
    val locks by single { LocksModule(config, messages, nexo) }

    listeners(
        LockItemListener(locks),
        ProtectionListener(locks),
        EntityProtectionListener(locks),
        TransferListener(locks),
        SelectModeListener(locks),
        PadlockListener(locks.padlocks),
    )
    if (nexo != null) listeners(NexoLockListener(locks))
    if (Plugins.isEnabled("DeeperWorld")) listeners(SectionSyncLockListener(locks))

    // Guild access follows the owner's current guild and the viewer's rank in it, so any membership change can affect every viewer
    val onGuildChange: (UUID?) -> Unit = {
        abyss.launch {
            delay(1.ticks)
            locks.padlocks.refreshAllViewers()
        }
    }
    GuildMembershipCache.listeners += onGuildChange

    // Lock data of blocks without a tile entity lives in the chunk, this clears it when the block goes away without an event our listeners see
    if (!cbdListenerRegistered) {
        CustomBlockData.registerListener(abyss)
        cbdListenerRegistered = true
    }

    // Players already online were sent their chunks before the listener existed
    abyss.launch {
        delay(1.ticks)
        Bukkit.getOnlinePlayers().forEach(locks.padlocks::showAll)
    }

    addCloseable {
        GuildMembershipCache.listeners -= onGuildChange
        locks.selectMode.endAll()
        locks.padlocks.close()
    }

    fun every(interval: Duration, action: () -> Unit) = launch {
        while (true) {
            delay(interval)
            action()
        }
    }

    every(PADLOCK_TICK_INTERVAL.ticks) { locks.padlocks.tick() }
    every(1.seconds) { locks.selectMode.tick() }
}.mainCommand {
    "lock" {
        description = "Lock related commands"
        "settings" {
            description = "Edit the players and options new locks start with"
            executes.asPlayer {
                get<LocksModule>().openSettings(player)
            }
        }
    }
}.gets<LocksModule>()
