package com.mineinabyss.features.locks.listeners

import com.mineinabyss.components.locks.lockData
import com.mineinabyss.features.locks.LocksModule
import com.mineinabyss.features.locks.lockHolder
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.ItemFrame
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDamageEvent.DamageCause
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.entity.ProjectileHitEvent
import org.bukkit.event.hanging.HangingBreakByEntityEvent
import org.bukkit.event.hanging.HangingBreakEvent
import org.bukkit.event.player.PlayerArmorStandManipulateEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerInteractEntityEvent

private val UNBLOCKABLE_DAMAGE = setOf(DamageCause.KILL, DamageCause.VOID, DamageCause.WORLD_BORDER)

private val EntityDamageEvent.playerAttacker: Player?
    get() = when (val damager = (this as? EntityDamageByEntityEvent)?.damager) {
        is Projectile -> damager.shooter as? Player
        else -> damager as? Player
    }

private val HangingBreakEvent.playerRemover: Player? get() = (this as? HangingBreakByEntityEvent)?.remover as? Player

class EntityProtectionListener(private val locks: LocksModule) : Listener {
    @EventHandler(ignoreCancelled = true)
    fun PlayerInteractEntityEvent.onInteractLockedArmorStand() {
        if (rightClicked is ArmorStand && locks.deniesUse(player, rightClicked.lockHolder)) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun PlayerArmorStandManipulateEvent.onManipulateLockedArmorStand() {
        if (locks.deniesUse(player, rightClicked.lockHolder, notify = false)) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun PlayerItemFrameChangeEvent.onChangeLockedItemFrame() {
        if (locks.deniesUse(player, itemFrame.lockHolder)) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun ProjectileHitEvent.onHitLockedItemFrame() {
        val frame = hitEntity as? ItemFrame ?: return
        if (locks.deniesBreak(entity.shooter as? Player, frame)) isCancelled = true
    }

    @EventHandler(ignoreCancelled = true)
    fun HangingBreakEvent.onBreakLockedHanging() {
        if (locks.deniesBreak(playerRemover, entity)) isCancelled = true
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun HangingBreakEvent.onBrokeLockedHanging() {
        locks.onLockedEntityRemoved(entity, playerRemover)
    }

    @EventHandler(ignoreCancelled = true)
    fun EntityDamageEvent.onDamageLocked() {
        if (entity is Player || cause in UNBLOCKABLE_DAMAGE || entity.lockData == null) return

        val attacker = playerAttacker
        when {
            attacker == null -> isCancelled = true
            entity is ArmorStand -> if (locks.deniesBreak(attacker, entity)) isCancelled = true
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun EntityDeathEvent.onLockedArmorStandDeath() {
        if (entity !is ArmorStand) return

        // ArmorStand.hurtServer never sets the killer
        locks.onLockedEntityRemoved(entity, damageSource.causingEntity as? Player)
    }

    @EventHandler(ignoreCancelled = true)
    fun PlayerFishEvent.onFishLockedEntity() {
        if (state != PlayerFishEvent.State.CAUGHT_ENTITY) return
        val caught = caught ?: return
        if (!locks.deniesBreak(player, caught)) return

        hook.remove()
        isCancelled = true
    }
}
