package com.mineinabyss.features.advancements

import com.mineinabyss.features.goals.Goal
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.idofront.messaging.success
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player

class AdvancementManager(
    private val config: AdvancementsConfig,
    val repository: GoalRepository,
) {
    fun autoStart(player: Player) {
        val completed = repository.allProgress(player).filterValues { it.completed }.keys
        var startedAny = false
        config.advancements.forEach { advancement ->
            if (!advancement.isUnlockedBy(completed)) return@forEach
            if (repository.startGoal(player, advancement.toGoal())) {
                startedAny = true
            }
        }
        if (startedAny)  {
            repository.seedCurrentRegions(player)
            repository.seedCompleted(player)
        }
    }

    fun onComplete(player: Player, goal: Goal) {
        player.success("Advancement unlocked: ${goal.name}")
        val completed = repository.allProgress(player).filterValues { it.completed }.keys
        var startedAny = false
        config.advancements
            .filter { goal.id in it.requires && it.isUnlockedBy(completed) }
            .forEach { gated ->
                if (repository.startGoal(player, gated.toGoal())) startedAny = true
            }
        if (startedAny) {
            repository.seedCurrentRegions(player)
            repository.seedCompleted(player)
        }
        // miav is an arbitrary name I picked for the advancement namespace (short for mineInAchievement), less annoying to write than "mineinabyss:" everytime
        val key = NamespacedKey("miav", goal.id)
        val advancement = Bukkit.getAdvancement(key) ?: return
        // criterion name is the advancement json's last path segment ("mia/id" -> "id"),
        // not the full goal id, since datapack folders can nest deeper than the criterion name does
        val criterion = goal.id.substringAfterLast("/")
        player.getAdvancementProgress(advancement).awardCriteria(criterion)
    }

    fun onReset(player: Player, goal: Goal) {
        val key = NamespacedKey("miav", goal.id)
        val advancement = Bukkit.getAdvancement(key) ?: return
        val criterion = goal.id.substringAfterLast("/")
        player.getAdvancementProgress(advancement).revokeCriteria(criterion)
    }


    fun revoke(player: Player, advancement: Advancement) {
        val completed = repository.allProgress(player).filterValues { it.completed }.keys - advancement.id
        val goal = advancement.toGoal()
        if (advancement.isUnlockedBy(completed)) repository.resetGoal(player, goal) else repository.removeGoal(player, goal)
        config.advancements
            .filter { advancement.id in it.requires && it.id !in completed }
            .forEach { repository.removeGoal(player, it.toGoal()) }
        onReset(player, goal)
    }
}
