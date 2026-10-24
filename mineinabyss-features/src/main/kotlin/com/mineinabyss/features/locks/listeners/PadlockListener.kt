package com.mineinabyss.features.locks.listeners

import com.destroystokyo.paper.event.player.PlayerUseUnknownEntityEvent
import com.mineinabyss.features.locks.display.PadlockDisplays
import com.mineinabyss.features.locks.lockHolder
import io.papermc.paper.event.packet.PlayerChunkLoadEvent
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent
import io.papermc.paper.event.player.PlayerTrackEntityEvent
import io.papermc.paper.event.player.PlayerUntrackEntityEvent
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.entity.EntityChangeBlockEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerToggleSneakEvent
import org.bukkit.event.world.ChunkUnloadEvent
import org.bukkit.event.world.WorldUnloadEvent

class PadlockListener(private val padlocks: PadlockDisplays) : Listener {
    @EventHandler
    fun PlayerChunkLoadEvent.onChunkSent() = padlocks.onChunkSent(player, chunk)

    @EventHandler
    fun PlayerChunkUnloadEvent.onChunkForgotten() = padlocks.onChunkForgotten(player, chunk)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerTrackEntityEvent.onTrack() = padlocks.onEntityTrackStarted(player, entity)

    @EventHandler
    fun PlayerUntrackEntityEvent.onUntrack() = padlocks.onEntityUntracked(player, entity)

    @EventHandler
    fun PlayerToggleSneakEvent.onSneak() = padlocks.onSneak(player, isSneaking)

    @EventHandler
    fun PlayerUseUnknownEntityEvent.onClickHitbox() = padlocks.onHitboxClick(player, entityId, isAttack, hand)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun BlockPlaceEvent.onPlace() = padlocks.onNeighbourChanged(block)

    // The broken block's own padlock is refreshed when its lock is removed
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun BlockBreakEvent.onBreak() = padlocks.onNeighbourChanged(block)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun EntityChangeBlockEvent.onChange() = padlocks.onBlockChanged(block)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerItemFrameChangeEvent.onRotate() {
        if (action == PlayerItemFrameChangeEvent.ItemFrameChangeAction.ROTATE) padlocks.refresh(itemFrame.lockHolder)
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() = padlocks.forget(player)

    @EventHandler
    fun ChunkUnloadEvent.onUnload() = padlocks.onChunkUnloaded(chunk)

    @EventHandler
    fun WorldUnloadEvent.onUnload() = padlocks.onWorldUnloaded(world)
}
