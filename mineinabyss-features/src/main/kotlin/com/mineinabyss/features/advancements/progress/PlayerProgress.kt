package com.mineinabyss.features.advancements.progress

import com.mineinabyss.features.advancements.AdvancementsConfig
import com.mineinabyss.features.advancements.menu.map.nodes.Node
import com.mineinabyss.features.advancements.menu.map.nodes.Requirement
import com.mineinabyss.features.goals.ConditionProgress
import com.mineinabyss.features.goals.repository.GoalRepository
import org.bukkit.entity.Player

class PlayerProgress(
    private val player: Player,
    private val config: AdvancementsConfig,
    private val repository: GoalRepository,
) {
    fun count(node: Node, requirement: Requirement): Int {
        val progress = repository.progress(player, node.id) ?: return 0
        if (progress.completed) return requirement.target // unlock commands complete a goal without filling its conditions
        val condition = config.byId(node.id)?.conditions?.getOrNull(requirement.index) ?: return 0
        return condition.current(progress.conditions[requirement.index] ?: ConditionProgress())
            .coerceAtMost(requirement.target)
    }

    fun stateOf(node: Node): NodeState = stateOf(node.id)

    fun stateOf(id: String): NodeState {
        val progress = repository.progress(player, id) ?: return NodeState.LOCKED
        return if (progress.completed) NodeState.COMPLETED else NodeState.IN_PROGRESS
    }
}
