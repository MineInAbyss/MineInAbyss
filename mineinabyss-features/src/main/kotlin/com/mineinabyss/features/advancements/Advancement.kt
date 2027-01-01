package com.mineinabyss.features.advancements

import com.mineinabyss.features.goals.Goal
import com.mineinabyss.features.goals.GoalCondition
import com.mineinabyss.features.goals.ItemCategory
import com.mineinabyss.features.helpers.ShorthandItemStack
import com.mineinabyss.geary.actions.Tasks
import kotlinx.serialization.Serializable

/**
 * @property rewards Handed out once per player along with onComplete, a reset does not bring them back
 * @property hidden Completes without a message or toast, for unlocking things that are not on the map
 */
@Serializable
data class Advancement(
    val id: String,
    val name: String,
    val description: String = "",
    val requires: List<String> = emptyList(),
    val conditions: List<GoalCondition> = emptyList(),
    val rewards: List<ShorthandItemStack> = emptyList(),
    val onComplete: Tasks? = null,
    val hidden: Boolean = false,
) {
    fun toGoal() = Goal(id, name, description, conditions)
}

@Serializable
data class AdvancementsConfig(
    val advancements: List<Advancement> = emptyList(),
    val itemCategories: List<ItemCategory> = emptyList(),
) {
    fun byId(id: String) = advancements.find { it.id == id }
}
