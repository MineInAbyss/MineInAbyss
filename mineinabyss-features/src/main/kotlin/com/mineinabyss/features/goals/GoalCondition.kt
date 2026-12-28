package com.mineinabyss.features.goals

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class FactKind {
    REGION_ENTER,
    CRAFT,
    KILL,
    CLIMB,
    PICKUP,
    CRAFT_ANY,
    COMPLETE,
    CATEGORY_PICKUP,
    WEAPON_SHOOT,
    PROJECTILE_SHOOT,
    WEAPON_HIT,
    PROJECTILE_HIT,
    ENTITY_HIT,
    JOIN,
    SELL,
    SMELT,
    FISH,
    EQUIP,
    EQUIP_COSMETIC,
    CHECKPOINT,
    FIND_CORPSE,
    NEAR_MOB,
    CLIMB_ROPE,
    THROW_PITON,
    GEARY_ACTION,
}

const val FACT_PAIR_SEPARATOR = "|"

fun pairFact(weapon: String, target: String) = "$weapon$FACT_PAIR_SEPARATOR$target"

class FactContext(
    val weapons: Collection<String> = emptyList(),
    val regions: Collection<String> = emptyList(),
) {
    companion object {
        val NONE = FactContext()
    }
}

fun List<String>.allowsAny(values: Collection<String>) = isEmpty() || any(values::contains)

@Serializable
data class ConditionProgress(
    val values: Set<String> = emptySet(),
    val count: Int = 0,
)

@Serializable
sealed interface GoalCondition {
    fun tracks(kind: FactKind, value: String): Boolean

    fun allows(context: FactContext) = true

    fun advance(current: ConditionProgress, value: String, amount: Int): ConditionProgress

    fun isMet(progress: ConditionProgress) = current(progress) >= target

    fun describe(progress: ConditionProgress): String

    val label: String

    val target: Int

    fun current(progress: ConditionProgress) = progress.count

    fun tally(progress: ConditionProgress) = "${current(progress).coerceAtMost(target)}/$target"
}

sealed interface CombatCondition : GoalCondition {
    val amount: Int

    override val target get() = amount
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(values = current.values + value, count = current.count + 1)
}

@Serializable
@SerialName("placeholder")
data object PlaceholderCondition : GoalCondition {
    override fun tracks(kind: FactKind, value: String) = false
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current
    override fun describe(progress: ConditionProgress) = "No condition set up yet"
    override val label get() = "Not set up yet"
    override val target get() = 1
    override fun current(progress: ConditionProgress) = 0
}

@Serializable
@SerialName("visit")
data class VisitCondition(
    val regions: List<String>,
    // subset count
    val amount: Int? = null,
) : GoalCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.REGION_ENTER && value in regions
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(values = current.values + value)
    override fun describe(progress: ConditionProgress) =
        "Visited ${tally(progress)}: ${regions.joinToString { if (it in progress.values) "✔$it" else it }}"
    override val label get() = if (regions.size == 1) "Visit ${regions.single()}" else "Visit $target places"
    override val target get() = amount ?: regions.size
    override fun current(progress: ConditionProgress) = progress.values.count { it in regions }
}

@Serializable
@SerialName("craft")
data class CraftCondition(
    val items: List<String>,
) : GoalCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.CRAFT && value in items
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(values = current.values + value)
    override fun isMet(progress: ConditionProgress) = progress.values.containsAll(items)
    override fun describe(progress: ConditionProgress) =
        "Crafted ${progress.values.size}/${items.size}: ${items.joinToString { if (it in progress.values) "✔$it" else it }}"
    override val label get() = if (items.size == 1) "Craft ${items.single()}" else "Craft ${items.size} items"
    override val target get() = items.size
    override fun current(progress: ConditionProgress) = progress.values.count { it in items }
}

@Serializable
@SerialName("kill")
data class KillCondition(
    val mob: String? = null,
    val mobs: List<String> = emptyList(),
    val weapons: List<String> = emptyList(),
    val regions: List<String> = emptyList(),
    val amount: Int = 1,
) : GoalCondition {
    private val names get() = (listOfNotNull(mob) + mobs).joinToString()

    override fun tracks(kind: FactKind, value: String) = kind == FactKind.KILL && (value == mob || value in mobs)
    override fun allows(context: FactContext) = weapons.allowsAny(context.weapons) && regions.allowsAny(context.regions)
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(count = current.count + 1)
    override fun describe(progress: ConditionProgress) = "Killed ${tally(progress)} $names"
    override val label get() = "Kill $names"
    override val target get() = amount
}

@Serializable
@SerialName("climb")
data class ClimbCondition(val count: Int = 1): GoalCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.CLIMB
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(count = current.count + 1)
    override fun describe(progress: ConditionProgress) = "Climbed ${tally(progress)} times"
    override val label get() = "Climb"
    override val target get() = count
}

@Serializable
@SerialName("pickup")
data class PickupCondition(
    val item: String,
    // amount > 1 is weird, don't use it yet
    val amount: Int = 1,
) : GoalCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.PICKUP && value == item
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(count = current.count + amount)
    override fun describe(progress: ConditionProgress) = "Picked up ${tally(progress)} $item"
    override val label get() = "Pick up $item"
    override val target get() = amount
}

@Serializable
@SerialName("craft_any")
data class CraftAnyCondition(
    val items: List<String>,
) : GoalCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.CRAFT_ANY && value in items
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(values = current.values + value)
    override fun describe(progress: ConditionProgress) =
        "Crafted ${progress.values.size}/${items.size}: ${items.joinToString { if (it in progress.values) "✔$it" else it }}"
    override val label get() = if (items.size == 1) "Craft ${items.single()}" else "Craft any of ${items.size} items"
    override val target get() = 1
    override fun current(progress: ConditionProgress) = progress.values.count { it in items }
}

@Serializable
@SerialName("category_pickup")
data class CategoryPickupCondition(
    val category: String,
    // amount > 1 is weird, don't use it yet
    val amount: Int = 1,
) : GoalCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.CATEGORY_PICKUP && value == category
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(count = current.count + amount)
    override fun describe(progress: ConditionProgress) = "Picked up ${tally(progress)} $category"
    override val label get() = "Pick up $category"
    override val target get() = amount
}

@Serializable
@SerialName("complete")
data class CompleteCondition(
    val goals: List<String>,
) : GoalCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.COMPLETE && value in goals
    override fun advance(current: ConditionProgress, value: String, amount: Int) = current.copy(values = current.values + value)
    override fun isMet(progress: ConditionProgress) = progress.values.containsAll(goals)
    override fun describe(progress: ConditionProgress) =
        "Completed ${progress.values.size}/${goals.size}: ${goals.joinToString { if (it in progress.values) "✔$it" else it }}"
    override val label get() = if (goals.size == 1) "Complete ${goals.single()}" else "Complete ${goals.size} advancements"
    override val target get() = goals.size
    override fun current(progress: ConditionProgress) = progress.values.count { it in goals }
}

@Serializable
@SerialName("weapon_shoot")
data class WeaponShootCondition(
    val weapons: List<String>,
    override val amount: Int = 1,
) : CombatCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.WEAPON_SHOOT && value in weapons
    override fun describe(progress: ConditionProgress) = "Shot ${tally(progress)} times with ${weapons.joinToString()}"
    override val label get() = if (weapons.size == 1) "Shoot with ${weapons.single()}" else "Shoot with ${weapons.size} weapons"
}

@Serializable
@SerialName("projectile_shoot")
data class ProjectileShootCondition(
    val projectiles: List<String>,
    override val amount: Int = 1,
) : CombatCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.PROJECTILE_SHOOT && value in projectiles
    override fun describe(progress: ConditionProgress) = "Shot ${tally(progress)} of ${projectiles.joinToString()}"
    override val label get() = if (projectiles.size == 1) "Shoot ${projectiles.single()}" else "Shoot any of ${projectiles.size} projectiles"
}

@Serializable
@SerialName("weapon_hit")
data class WeaponHitCondition(
    val weapons: List<String>,
    override val amount: Int = 1,
) : CombatCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.WEAPON_HIT && value in weapons
    override fun describe(progress: ConditionProgress) = "Hit ${tally(progress)} entities with ${weapons.joinToString()}"
    override val label get() = if (weapons.size == 1) "Hit with ${weapons.single()}" else "Hit with ${weapons.size} weapons"
}

@Serializable
@SerialName("entity_hit")
data class EntityHitCondition(
    val weapons: List<String> = emptyList(),
    val targets: List<String> = emptyList(),
    override val amount: Int = 1,
) : CombatCondition {
    override fun tracks(kind: FactKind, value: String): Boolean {
        if (kind != FactKind.ENTITY_HIT) return false
        val weapon = value.substringBefore(FACT_PAIR_SEPARATOR)
        val target = value.substringAfter(FACT_PAIR_SEPARATOR)
        return (weapons.isEmpty() || weapon in weapons) && (targets.isEmpty() || target in targets)
    }

    override fun describe(progress: ConditionProgress) =
        "Hit ${tally(progress)} ${targets.ifEmpty { listOf("entities") }.joinToString()}" +
            if (weapons.isEmpty()) "" else " with ${weapons.joinToString()}"
    override val label get() = "Hit ${targets.singleOrNull() ?: "entities"}"
}

@Serializable
@SerialName("projectile_hit")
data class ProjectileHitCondition(
    val projectiles: List<String>,
    override val amount: Int = 1,
) : CombatCondition {
    override fun tracks(kind: FactKind, value: String) = kind == FactKind.PROJECTILE_HIT && value in projectiles
    override fun describe(progress: ConditionProgress) = "Hit ${tally(progress)} entities with ${projectiles.joinToString()}"
    override val label get() = if (projectiles.size == 1) "Hit with ${projectiles.single()}" else "Hit with ${projectiles.size} projectiles"
}