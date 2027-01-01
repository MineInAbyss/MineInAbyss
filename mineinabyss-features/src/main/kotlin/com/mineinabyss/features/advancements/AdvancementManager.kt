package com.mineinabyss.features.advancements

import com.mineinabyss.features.abyss
import com.mineinabyss.features.goals.ConditionProgress
import com.mineinabyss.features.goals.Goal
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.features.helpers.actionContext
import com.mineinabyss.features.helpers.runIn
import com.mineinabyss.idofront.messaging.success
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

enum class NodeState { LOCKED, IN_PROGRESS, COMPLETED }

class AdvancementManager(
    private val config: AdvancementsConfig,
    private val repository: GoalRepository,
    private val vanilla: VanillaAdvancements,
) {
    fun onLoaded(player: Player) {
        repository.trackAll(player)
        repository.seedCurrentRegions(player)
        repository.seedCompleted(player)
        config.advancements.filter { isCompleted(player, it.id) }.forEach { grantRewards(player, it) }
        repository.completeReady(player)
    }

    fun isUnlocked(player: Player, id: String) = requiresOf(id).all { isCompleted(player, it) }

    fun onComplete(player: Player, goal: Goal) {
        val advancement = config.byId(goal.id) ?: return
        if (!advancement.hidden) {
            player.success("Advancement unlocked: ${advancement.name}")
            vanilla.award(player, advancement.id)
        }
        grantRewards(player, advancement)
        repository.completeReady(player)
    }

    private fun grantRewards(player: Player, advancement: Advancement) {
        if (advancement.rewards.isEmpty() && advancement.onComplete == null) return
        if (repository.progress(player, advancement.id)?.rewardClaimed == true) return

        val items = advancement.rewards.map { reward ->
            reward.toItemStackOrNull() ?: return abyss.logger.w("Advancement ${advancement.id} has an unknown item as reward, ${player.name} gets nothing until it is fixed")
        }
        player.give(items.flatMap { it.fullStacks() })
        repository.markRewardClaimed(player, advancement.toGoal())
        advancement.onComplete?.runIn(actionContext(player))
    }

    fun complete(player: Player, advancement: Advancement) = repository.forceComplete(player, advancement.toGoal())

    fun reset(player: Player, advancement: Advancement) {
        revoke(player, advancement)
        repository.seedCurrentRegions(player)
    }

    fun resetAll(player: Player) {
        config.advancements.forEach { revoke(player, it) }
        repository.seedCurrentRegions(player)
    }

    fun revoke(player: Player, advancement: Advancement) {
        repository.resetGoal(player, advancement.toGoal(), keepClaimed = true)
        vanilla.revoke(player, advancement.id)
    }

    fun requiresOf(id: String) = config.byId(id)?.requires.orEmpty()

    /** In the order they have to be completed, ends with the advancement itself */
    fun withRequirements(id: String): Set<String> = requiresOf(id).flatMapTo(mutableSetOf(), ::withRequirements) + id

    fun stateOf(player: Player, id: String) = when {
        isCompleted(player, id) -> NodeState.COMPLETED
        isUnlocked(player, id) -> NodeState.IN_PROGRESS
        else -> NodeState.LOCKED
    }

    fun progressOf(player: Player, advancement: Advancement, condition: Int) =
        repository.progress(player, advancement.id)?.conditions?.get(condition) ?: ConditionProgress()

    private fun isCompleted(player: Player, id: String) = repository.progress(player, id)?.completed == true
}

/** Paper refuses to give more than fits in one stack */
private fun ItemStack.fullStacks() = (0..<amount step maxStackSize).map { asQuantity(minOf(amount - it, maxStackSize)) }
