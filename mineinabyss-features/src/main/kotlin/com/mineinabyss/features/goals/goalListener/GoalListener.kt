package com.mineinabyss.features.goals.goalListener

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.features.goals.FactContext
import com.mineinabyss.features.goals.FactKind
import com.mineinabyss.features.goals.GoalRegions
import com.mineinabyss.features.goals.ItemCategories
import com.mineinabyss.features.goals.PlayerGearyActionEvent
import com.mineinabyss.features.goals.SellCondition
import com.mineinabyss.features.goals.repository.GoalRepository
import io.papermc.paper.event.player.PlayerPurchaseEvent
import org.bukkit.Bukkit
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Entity
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.entity.Projectile
import org.bukkit.entity.ThrowableProjectile
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDeathEvent
import org.bukkit.event.inventory.CraftItemEvent
import org.bukkit.event.inventory.FurnaceExtractEvent
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.SmithItemEvent
import org.bukkit.event.player.PlayerFishEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack


class GoalListener(
    private val repository: GoalRepository,
    private val categories: ItemCategories,
    private val onLoaded: (Player) -> Unit,
) : Listener {
    init {
        Bukkit.getOnlinePlayers().forEach(::load)
    }

    @EventHandler
    fun PlayerJoinEvent.onJoin() = load(player)

    private fun load(player: Player) {
        abyss.launch {
            repository.loadPlayer(player)
            if (repository.isLoaded(player)) onLoaded(player)
        }
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() = repository.unloadPlayer(player)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun CraftItemEvent.onCraft() = recordCraft(inventory.result ?: recipe.result)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun SmithItemEvent.onSmith() {
        recordCraft(inventory.result ?: return)
    }

    private fun InventoryClickEvent.recordCraft(result: ItemStack) {
        val player = whoClicked as? Player ?: return
        if (!takesResult(result)) return
        result.itemFactIds(player.world).forEach {
            repository.recordFact(player, FactKind.CRAFT, it)
            repository.recordFact(player, FactKind.CRAFT_ANY, it)
        }
    }

    private fun InventoryClickEvent.takesResult(result: ItemStack) = when (action) {
        InventoryAction.NOTHING -> false
        // full inventory click still fires
        InventoryAction.MOVE_TO_OTHER_INVENTORY -> whoClicked.inventory.storageContents.any {
            it == null || it.isEmpty || it.isSimilar(result) && it.amount < it.maxStackSize
        }
        else -> true
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun EntityDeathEvent.onKill() {
        val killer = entity.killer ?: return
        val weapon = if (damageSource.causingEntity == killer) weaponAgainst(killer, damageSource.directEntity, entity) else null
        val context = FactContext(weapon?.itemFactIds(killer.world).orEmpty(), GoalRegions.at(entity.location))
        repository.recordFactAny(killer, FactKind.KILL, entity.killFactIds(), context = context)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerPurchaseEvent.onTrade() {
        val given = trade.ingredients.filterNot { it.isEmpty }.flatMap { it.itemFactIds(player.world) }
        val facts = given + categories.categoriesOf(given).map(SellCondition::categoryFact)
        repository.recordFactAny(player, FactKind.SELL, facts, context = FactContext(regions = GoalRegions.at(player.location)))
    }

    @EventHandler
    fun FurnaceExtractEvent.onSmelt() =
        repository.recordFactAny(player, FactKind.SMELT, itemStack.itemFactIds(player.world), itemAmount)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerFishEvent.onFish() {
        if (state != PlayerFishEvent.State.CAUGHT_FISH) return
        val item = (caught as? Item)?.itemStack ?: return
        repository.recordFactAny(player, FactKind.FISH, item.itemFactIds(player.world))
    }

    @EventHandler
    fun PlayerGearyActionEvent.onGearyAction() = repository.recordFact(player, FactKind.GEARY_ACTION, id)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun EntityDamageByEntityEvent.onDamage() {
        val player = damager as? Player ?: (damager as? Projectile)?.shooter as? Player ?: return
        if (entity == player) return
        repository.recordFactAny(player, FactKind.ENTITY_HIT, entityHitFactIds(weaponAgainst(player, damager, entity), entity, player.world))
    }

    private fun weaponAgainst(attacker: Player, direct: Entity?, victim: Entity): ItemStack? = victim.skillWeapon(attacker)
        ?: if (direct is Projectile) direct.firedFrom ?: direct.item else attacker.inventory.itemInMainHand

    private val Projectile.firedFrom get() = (this as? AbstractArrow)?.weapon
    private val Projectile.item
        get() = when (this) {
            is AbstractArrow -> itemStack
            is ThrowableProjectile -> item
            else -> null
        }
}
