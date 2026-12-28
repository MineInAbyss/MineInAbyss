package com.mineinabyss.features.goals.goalListener

import com.mineinabyss.features.goals.FactKind
import com.mineinabyss.features.goals.ItemCategories
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.features.helpers.nextTick
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.CraftingInventory
import org.bukkit.inventory.ItemStack
import java.util.*

class ItemGainListener(
    private val repository: GoalRepository,
    private val categories: ItemCategories,
) : Listener {
    private class Held(val items: Map<String, Int>, val categories: Map<String, Int>)

    private val held = HashMap<UUID, Held>()
    private val pending = HashSet<UUID>()

    fun startTracking(player: Player) {
        held[player.uniqueId] = player.count()
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() {
        held -= player.uniqueId
    }

    @EventHandler
    fun PlayerInventorySlotChangeEvent.onSlotChange() {
        if (player.uniqueId !in held || !pending.add(player.uniqueId)) return
        val player = player
        nextTick {
            pending -= player.uniqueId
            update(player)
        }
    }

    private fun update(player: Player) {
        val before = held[player.uniqueId] ?: return
        val now = player.count()
        held[player.uniqueId] = now
        gained(before.items, now.items).forEach { (id, amount) -> repository.recordFact(player, FactKind.PICKUP, id, amount) }
        gained(before.categories, now.categories).forEach { (id, amount) -> repository.recordFact(player, FactKind.CATEGORY_PICKUP, id, amount) }
    }

    private fun Player.count(): Held {
        val items = HashMap<String, Int>()
        val inCategories = HashMap<String, Int>()
        heldStacks().forEach { stack ->
            val ids = stack.itemFactIds(world)
            ids.forEach { items.merge(it, stack.amount, Int::plus) }
            categories.categoriesOf(ids).forEach { inCategories.merge(it, stack.amount, Int::plus) }
        }
        return Held(items, inCategories)
    }

    private fun Player.heldStacks(): List<ItemStack> {
        val grid = (openInventory.topInventory as? CraftingInventory)?.matrix.orEmpty()
        return (inventory.contents.toList() + itemOnCursor + grid).filterNotNull().filterNot { it.isEmpty }
    }

    companion object {
        fun gained(before: Map<String, Int>, now: Map<String, Int>): Map<String, Int> =
            now.mapValues { (id, amount) -> amount - (before[id] ?: 0) }.filterValues { it > 0 }
    }
}
