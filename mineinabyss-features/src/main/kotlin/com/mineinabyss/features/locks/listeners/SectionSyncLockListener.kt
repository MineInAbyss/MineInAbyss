package com.mineinabyss.features.locks.listeners

import com.mineinabyss.deeperworld.event.BlockSyncEvent
import com.mineinabyss.deeperworld.event.SyncType
import com.mineinabyss.features.locks.LockStorage
import com.mineinabyss.features.locks.LocksModule
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener

/** Only registered while DeeperWorld is enabled */
class SectionSyncLockListener(private val locks: LocksModule) : Listener {
    // DeeperWorld then sets the linked block to air or to a copy of the placed one without any event, so a lock left on it would be stale.
    // The lock item of a mirrored lock is refunded through the block that was broken
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun BlockSyncEvent.onSync() {
        val placed = block.type.takeIf { type == SyncType.PLACE }
        LockStorage.clearOverwrittenMirror(block, placed)?.let(locks.padlocks::refreshBlock)
    }
}
