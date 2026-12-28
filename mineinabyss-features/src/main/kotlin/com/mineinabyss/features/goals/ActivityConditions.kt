package com.mineinabyss.features.goals

import com.mineinabyss.geary.autoscan.ExcludeAutoScan
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

sealed interface CountCondition : GoalCondition {
    val amount: Int

    override val target get() = amount
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(count = current.count + amount)
}

@Serializable
@ExcludeAutoScan
@SerialName("join")
data object JoinCondition : CountCondition {
    override val amount get() = 1
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.JOIN
    override fun describe(progress: ConditionProgress) = "Joined the server"
    override val label get() = "Join the server"
}

@Serializable
@ExcludeAutoScan
@SerialName("sell")
data class SellCondition(
    val items: List<String> = emptyList(),
    val category: String? = null,
    val regions: List<String> = emptyList(),
    override val amount: Int = 1,
) : CountCondition {
    init {
        require(items.isNotEmpty() || category != null) { "A sell condition needs items or a category" }
    }

    private val names get() = (items + listOfNotNull(category)).joinToString()

    override fun tracks(kind: FactKind, value: String) = kind == FactKind.SELL && (value in items || category != null && value == categoryFact(category))
    override fun allows(context: FactContext) = regions.allowsAny(context.regions)
    override fun describe(progress: ConditionProgress) = "Sold ${tally(progress)} $names"
    override val label get() = "Sell $names"

    companion object {
        fun categoryFact(category: String) = "#$category"
    }
}

@Serializable
@ExcludeAutoScan
@SerialName("smelt")
data class SmeltCondition(
    val items: List<String> = emptyList(),
    override val amount: Int = 1,
) : CountCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.SMELT && (items.isEmpty() || value in items)
    override fun describe(progress: ConditionProgress) = "Smelted ${tally(progress)} ${items.joinToString().ifEmpty { "items" }}"
    override val label get() = "Smelt ${items.singleOrNull() ?: "items"}"
}

@Serializable
@ExcludeAutoScan
@SerialName("fish")
data class FishCondition(
    val items: List<String> = emptyList(),
    override val amount: Int = 1,
) : CountCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.FISH && (items.isEmpty() || value in items)
    override fun describe(progress: ConditionProgress) = "Caught ${tally(progress)} ${items.joinToString().ifEmpty { "fish" }}"
    override val label get() = "Catch ${items.singleOrNull() ?: "fish"}"
}

@Serializable
@ExcludeAutoScan
@SerialName("equip")
data class EquipCondition(val items: List<String>) : CountCondition {
    override val amount get() = 1
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.EQUIP && value in items
    override fun describe(progress: ConditionProgress) = "Equipped ${tally(progress)} ${items.joinToString()}"
    override val label get() = "Equip ${items.singleOrNull() ?: "any of ${items.size} items"}"
}

@Serializable
@ExcludeAutoScan
@SerialName("equip_cosmetic")
data class EquipCosmeticCondition(val cosmetics: List<String> = emptyList()) : CountCondition {
    override val amount get() = 1
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.EQUIP_COSMETIC && (cosmetics.isEmpty() || value in cosmetics)
    override fun describe(progress: ConditionProgress) = "Equipped ${tally(progress)} cosmetics"
    override val label get() = "Equip a cosmetic"
}

@Serializable
@ExcludeAutoScan
@SerialName("checkpoint")
data class CheckpointCondition(val checkpoints: List<String> = emptyList()) : CountCondition {
    override val amount get() = 1
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.CHECKPOINT && (checkpoints.isEmpty() || value in checkpoints)
    override fun describe(progress: ConditionProgress) = "Reached ${tally(progress)} respawn checkpoints"
    override val label get() = "Reach a respawn checkpoint"
}

@Serializable
@ExcludeAutoScan
@SerialName("find_corpses")
data class FindCorpsesCondition(
    val items: List<String>,
    val amount: Int = 1,
    val radius: Double = 25.0,
    val corpse: String = "praying_skeleton",
) : GoalCondition {
    fun fact(position: String) = "$prefix$position"

    private val prefix get() = "$corpse$FACT_PAIR_SEPARATOR$radius$FACT_PAIR_SEPARATOR"

    override fun tracks(kind: FactKind, value: String) = kind == FactKind.FIND_CORPSE && value.startsWith(prefix)
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(values = current.values + value)
    override fun describe(progress: ConditionProgress) = "Found ${tally(progress)} corpses"
    override val label get() = "Find $amount corpses"
    override val target get() = amount
    override fun current(progress: ConditionProgress) = progress.values.size
}

@Serializable
@ExcludeAutoScan
@SerialName("survive_near")
data class SurviveNearCondition(
    val mobs: List<String>,
    val seconds: Int,
    val radius: Double = 16.0,
) : GoalCondition {
    val fact get() = "${mobs.joinToString(",")}$FACT_PAIR_SEPARATOR$radius"

    override fun tracks(kind: FactKind, value: String) = kind == FactKind.NEAR_MOB && value == fact
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(count = amount)
    override fun describe(progress: ConditionProgress) = "Survived ${tally(progress)} seconds near ${mobs.joinToString()}"
    override val label get() = "Survive near ${mobs.joinToString()}"
    override val target get() = seconds
}

@Serializable
@ExcludeAutoScan
@SerialName("climb_rope")
data class ClimbRopeCondition(val own: Boolean = true, override val amount: Int = 1) : CountCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.CLIMB_ROPE && (!own || value == OWN)
    override fun describe(progress: ConditionProgress) = "Climbed ${tally(progress)} ropes"
    override val label get() = if (own) "Climb your own rope" else "Climb a rope"

    companion object {
        const val OWN = "own"
        const val OTHER = "other"
    }
}

@Serializable
@ExcludeAutoScan
@SerialName("throw_piton")
data class ThrowPitonCondition(override val amount: Int = 1) : CountCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.THROW_PITON
    override fun describe(progress: ConditionProgress) = "Threw ${tally(progress)} fusing pitons"
    override val label get() = "Throw a fusing piton"
}

@Serializable
@ExcludeAutoScan
@SerialName("geary_action")
data class GearyActionCondition(
    val id: String,
    val text: String? = null,
    override val amount: Int = 1,
) : CountCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.GEARY_ACTION && value == id
    override fun describe(progress: ConditionProgress) = "$label ${tally(progress)}"
    override val label get() = text ?: id
}
