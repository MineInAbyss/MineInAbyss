package com.mineinabyss.features.goals.goalListener

import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.HandlerList
import org.bukkit.event.player.PlayerEvent
import org.bukkit.inventory.ItemStack

class PlayerShootProjectileEvent(
    player: Player,
    val weapon: ItemStack?,
    val projectile: ItemStack?,
) : PlayerEvent(player) {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}

class PlayerProjectileDamageEvent(
    player: Player,
    val weapon: ItemStack?,
    val projectile: ItemStack?,
    val victim: Entity,
) : PlayerEvent(player) {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}
