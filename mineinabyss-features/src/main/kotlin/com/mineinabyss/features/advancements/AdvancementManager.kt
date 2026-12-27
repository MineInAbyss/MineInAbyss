package com.mineinabyss.features.advancements

import com.mineinabyss.features.goals.ConditionProgress
import com.mineinabyss.features.goals.Goal
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.idofront.messaging.success
import org.bukkit.entity.Player

enum class NodeState { LOCKED, IN_PROGRESS, COMPLETED }

class AdvancementManager(
    private val config: AdvancementsConfig,
    private val repository: GoalRepository,
    private val vanilla: VanillaAdvancements,
) {
    fun startUnlocked(player: Player) {
        val completed = completedIds(player)
        config.advancements.filter { it.isUnlockedBy(completed) }.forEach { repository.startGoal(player, it.toGoal()) }
        repository.seedCurrentRegions(player)
        repository.seedCompleted(player)
    }

    fun onComplete(player: Player, goal: Goal) {
        player.success("Advancement unlocked: ${goal.name}")
        startUnlocked(player)
        vanilla.award(player, goal.id)
    }

    fun complete(player: Player, advancement: Advancement) = repository.forceComplete(player, advancement.toGoal())

    fun reset(player: Player, advancement: Advancement) {
        repository.resetGoal(player, advancement.toGoal())
        vanilla.revoke(player, advancement.id)
        repository.seedCurrentRegions(player)
    }

    /** Also stops the advancements after it that are not completed yet */
    fun revoke(player: Player, advancement: Advancement) {
        val completed = completedIds(player) - advancement.id
        if (advancement.isUnlockedBy(completed)) repository.resetGoal(player, advancement.toGoal())
        else repository.removeGoal(player, advancement.toGoal())
        config.advancements
            .filter { advancement.id in it.requires && it.id !in completed }
            .forEach { repository.removeGoal(player, it.toGoal()) }
        vanilla.revoke(player, advancement.id)
    }

    fun requiresOf(id: String) = config.byId(id)?.requires.orEmpty()

    /** In the order they have to be completed, ends with the advancement itself */
    fun withRequirements(id: String): Set<String> = requiresOf(id).flatMapTo(mutableSetOf(), ::withRequirements) + id

    fun stateOf(player: Player, id: String) = when (repository.progress(player, id)?.completed) {
        null -> NodeState.LOCKED
        false -> NodeState.IN_PROGRESS
        true -> NodeState.COMPLETED
    }

    fun progressOf(player: Player, advancement: Advancement, condition: Int) =
        repository.progress(player, advancement.id)?.conditions?.get(condition) ?: ConditionProgress()

    private fun completedIds(player: Player) = repository.allProgress(player).filterValues { it.completed }.keys
}
