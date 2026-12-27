package com.mineinabyss.features.advancements

import com.mineinabyss.features.goals.Goal
import com.mineinabyss.features.goals.GoalCondition
import com.mineinabyss.features.goals.ItemCategory
import kotlinx.serialization.Serializable


@Serializable
data class Advancement(
    val id: String,
    val name: String,
    val description: String = "",
    val requires: List<String> = emptyList(),
    val conditions: List<GoalCondition> = emptyList(),
) {
    fun toGoal() = Goal(id, name, description, conditions)

    fun isUnlockedBy(completedIds: Set<String>) = completedIds.containsAll(requires)
}

@Serializable
data class AdvancementsConfig(
    val advancements: List<Advancement> = emptyList(),
    val itemCategories: List<ItemCategory> = emptyList(),
) {
    fun byId(id: String): Advancement? { return advancements.find { it.id == id } }
}
