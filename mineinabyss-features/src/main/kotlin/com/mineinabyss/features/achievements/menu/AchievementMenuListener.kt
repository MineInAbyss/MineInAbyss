package com.mineinabyss.features.achievements.menu

import io.papermc.paper.event.player.PlayerArmSwingEvent
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.entity.EntityDismountEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInputEvent
import org.bukkit.event.player.PlayerInteractAtEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerToggleSneakEvent
import org.bukkit.inventory.EquipmentSlot

class AchievementMenuListener(private val menus: MenusHolder) : Listener {

    @EventHandler
    fun PlayerQuitEvent.onQuit() {
        menus.tryRemovePlayer(player)
    }

    @EventHandler
    fun PlayerToggleSneakEvent.onSneak() {
        if (player.isSneaking) {
            menus.tryRemovePlayer(player)
        }
    }

    @EventHandler
    fun EntityDismountEvent.onDismount() {
        if (entity is Player) {
            menus.tryRemovePlayer(entity as Player)
        }
    }

   @EventHandler(ignoreCancelled = true)
   fun EntityDamageEvent.onDamage() {
        if (entity is Player) {
            menus.tryRemovePlayer(entity as Player)
        }
    }

    @EventHandler
    fun PlayerDeathEvent.onDeath() {
        menus.tryRemovePlayer(player)
    }
    @EventHandler
    fun PlayerTeleportEvent.onTeleport() {
            menus.tryRemovePlayer(player)
    }

    @EventHandler
    fun PlayerItemHeldEvent.onItemHeld() {
        val menu = menus.getMenu(player) ?: return
        val notches = (newSlot - previousSlot + 4).mod(9) - 4
        menu.scroll(-notches)
    }

    @EventHandler
    fun PlayerSwapHandItemsEvent.onSwapHands() {
        if (menus.getMenu(player) != null) isCancelled = true
    }

    @EventHandler
    fun PlayerDropItemEvent.onDrop() {
        val menu = menus.getMenu(player) ?: return
        isCancelled = true
        menu.hideInventorySoon()
    }

    @EventHandler
    fun PlayerArmSwingEvent.onArmSwing() {
        val menu = menus.getMenu(player) ?: return
        isCancelled = true
        menu.click()
    }

    @EventHandler
    fun PlayerInteractAtEntityEvent.onRightClick() {
        val menu = menus.getMenu(player) ?: return
        isCancelled = true
        menu.hideInventorySoon() // cancelling sends the inventory again
        if (hand == EquipmentSlot.HAND) menu.rightClick()
    }

    @EventHandler
    fun PlayerInteractEvent.onInteract() {
        if (menus.getMenu(player) != null) isCancelled = true
    }

    @EventHandler
    fun PlayerInputEvent.onInput() {
        menus.getMenu(player)?.input = input
    }

}
