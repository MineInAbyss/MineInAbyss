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
    private val held = HashMap<UUID, Held>()
    private val pending = HashSet<UUID>()

    fun startTracking(player: Player) {
        val now = player.countHeld(categories)
        held[player.uniqueId] = now
        repository.recordHeld(player, now)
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
        val now = player.countHeld(categories)
        held[player.uniqueId] = now
        repository.recordHeld(player, now, before)
    }
}

class Held(val items: Map<String, Int>, val categories: Map<String, Int>)

/** Records how many of each item [player] holds now, leaving out the ones that are the same as [before] */
fun GoalRepository.recordHeld(player: Player, now: Held, before: Held? = null) {
    changed(before?.items.orEmpty(), now.items).forEach { (id, amount) -> recordFact(player, FactKind.PICKUP, id, amount) }
    changed(before?.categories.orEmpty(), now.categories).forEach { (id, amount) -> recordFact(player, FactKind.CATEGORY_PICKUP, id, amount) }
}

fun Player.countHeld(categories: ItemCategories): Held {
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

private fun changed(before: Map<String, Int>, now: Map<String, Int>) =
    (before.keys + now.keys).associateWith { now[it] ?: 0 }.filter { (id, amount) -> amount != (before[id] ?: 0) }
