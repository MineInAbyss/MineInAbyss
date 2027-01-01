package com.mineinabyss.features.locks.listeners

import com.mineinabyss.features.locks.LocksModule
import com.mineinabyss.features.locks.lockHolder
import org.bukkit.event.Event
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent

class LockItemListener(private val locks: LocksModule) : Listener {
    // HIGH so claim plugins have already denied blocks the player may not use, and DeeperWorld has yet to open or fill containers at HIGHEST.
    // Locks the player can manage are still opened when denied, since listeners like the lectern one in MiscListener deny those too
    @EventHandler(priority = EventPriority.HIGH)
    fun PlayerInteractEvent.onUseLockItem() {
        val hand = hand ?: return

        if (action == Action.RIGHT_CLICK_AIR && player.isSneaking && locks.isLockItem(item, player.world)) return locks.openSettings(player)

        if (action != Action.RIGHT_CLICK_BLOCK) return
        val block = clickedBlock?.takeIf(locks.lockables::isLockable) ?: return

        // Integrations like Nexo handle lock items on their own blocks, inside interaction events fired before this one
        if (locks.lockables.isCustom(block) && !locks.isOffHandRetry(player, hand)) return

        val denied = useInteractedBlock() == Event.Result.DENY
        if (!locks.useLockItem(player, item, hand, denied, block.lockHolder)) return

        setUseInteractedBlock(Event.Result.DENY)
        setUseItemInHand(Event.Result.DENY)
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun PlayerInteractEntityEvent.onLockEntity() {
        if (!locks.lockables.isLockable(rightClicked)) return

        val item = player.inventory.getItem(hand)
        if (locks.useLockItem(player, item, hand, denied = false, rightClicked.lockHolder)) isCancelled = true
    }
}
