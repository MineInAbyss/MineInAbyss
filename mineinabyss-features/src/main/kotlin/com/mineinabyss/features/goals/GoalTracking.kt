package com.mineinabyss.features.goals

import com.mineinabyss.dependencies.MutableDI
import com.mineinabyss.features.abyss
import com.mineinabyss.features.goals.goalListener.ClimbFactListener
import com.mineinabyss.features.goals.goalListener.CosmeticFactListener
import com.mineinabyss.features.goals.goalListener.GoalListener
import com.mineinabyss.features.goals.goalListener.GoalTicker
import com.mineinabyss.features.goals.goalListener.ItemGainListener
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.idofront.features.launch
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.plugin.Plugins
import com.mineinabyss.idofront.time.ticks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.bukkit.Bukkit
import org.bukkit.entity.Player

fun MutableDI.trackGoals(
    repository: GoalRepository,
    itemCategories: List<ItemCategory>,
    onLoaded: (Player) -> Unit = repository::seedCurrentRegions,
) {
    val categories = ItemCategories(itemCategories)
    val ticker = GoalTicker(repository)
    val gains = ItemGainListener(repository, categories)

    listeners(ticker, gains, GoalListener(repository, categories) { player ->
        // Can start tracking goals, and facts only count for goals that are tracked
        onLoaded(player)
        gains.startTracking(player)
        repository.recordFact(player, FactKind.JOIN)
    })
    if (Plugins.isEnabled("StaminaClimb")) listeners(ClimbFactListener(repository))
    if (Plugins.isEnabled("HMCCosmetics")) listeners(CosmeticFactListener(repository))

    launch {
        while (true) {
            repository.eachTracked { ticker.tickRegions(it) }
            delay(4.ticks)
        }
    }
    launch {
        while (true) {
            repository.eachTracked { ticker.tickSecond(it) }
            delay(20.ticks)
        }
    }
}

private inline fun GoalRepository.eachTracked(tick: (Player) -> Unit) = Bukkit.getOnlinePlayers().toList().forEach { player ->
    if (!isLoaded(player)) return@forEach
    try {
        tick(player)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        abyss.logger.e("Could not track goals of ${player.name}: ${e.message}", e)
    }
}
