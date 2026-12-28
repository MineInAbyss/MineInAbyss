package com.mineinabyss.features.goals.repository

import com.mineinabyss.features.goals.ConditionProgress
import com.mineinabyss.features.goals.FactKind
import com.mineinabyss.features.goals.FactContext
import com.mineinabyss.features.goals.Goal
import com.mineinabyss.features.goals.GoalCondition
import com.mineinabyss.features.goals.GoalRegions
import com.mineinabyss.features.goals.dataStore.GoalProgress
import com.mineinabyss.features.goals.dataStore.GoalProgressStore
import com.mineinabyss.idofront.datastore.launchWrite
import com.mineinabyss.idofront.datastore.read
import com.mineinabyss.idofront.messaging.success
import org.bukkit.entity.Player
import kotlin.time.Clock


class GoalRepository(
    private val goals: List<Goal>,
    private val cache: GoalCache,
    private val store: GoalProgressStore,
) {
    /** Goals that are not unlocked yet still gain progress, they complete through [completeReady] */
    var isUnlocked: (Player, Goal) -> Boolean = { _, _ -> true }

    var onComplete: (Player, Goal) -> Unit = onComplete@{ player, goal ->
        player.success("Goal completed: ${goal.name}") //TODO proper completion notification/rewards

    }

    suspend fun loadPlayer(player: Player) {
        val stored = player.read { store.getAll(player) }
        // only store online players
        if (player.isOnline) cache.load(player, stored)
    }

    fun unloadPlayer(player: Player)  { return  cache.unload(player) }

    fun isLoaded(player: Player) = cache.isLoaded(player)

    fun progress(player: Player, goalId: String): GoalProgress? { return  cache[player, goalId] }

    fun allProgress(player: Player): Map<String, GoalProgress>  {return  cache.all(player) }

    fun hasGoal(player: Player, goal: Goal): Boolean {
        return cache[player, goal.id] != null
    }

    fun startGoal(player: Player, goal: Goal): Boolean {
        if (!cache.isLoaded(player)) return false
        if (cache[player, goal.id] != null) return false // already tracked
        persist(player, goal.id, GoalProgress())
        return true // tracking start
    }

    /** Nothing is stored until a goal has progress */
    fun trackAll(player: Player) = goals.forEach { cache.putIfAbsent(player, it.id, GoalProgress()) }

    fun forceComplete(player: Player, goal: Goal) {
        val current = cache[player, goal.id]
        if (current?.completed == true) return
        complete(player, goal, current ?: GoalProgress())
    }

    fun completeReady(player: Player) = inProgress(player).forEach { goal ->
        // Completing one can already have completed another
        val progress = cache[player, goal.id]?.takeUnless { it.completed } ?: return@forEach
        if (goal.validate(progress) && isUnlocked(player, goal)) complete(player, goal, progress)
    }

    private fun complete(player: Player, goal: Goal, progress: GoalProgress) {
        persist(player, goal.id, progress.copy(completed = true, completionTime = Clock.System.now()))
        onComplete(player, goal)
        recordFact(player, FactKind.COMPLETE, goal.id)
    }

    fun seedCompleted(player: Player) {
        allProgress(player).filterValues { it.completed }.keys.forEach {
            recordFact(player, FactKind.COMPLETE, it)
        }
    }


    // For goals whose rewards are claimed after completion (quests); updateProgress won't touch completed goals
    fun markRewardClaimed(player: Player, goal: Goal) {
        val current = cache[player, goal.id] ?: return
        if (current.rewardClaimed) return
        persist(player, goal.id, current.copy(rewardClaimed = true))
    }

    // reset progress
    fun resetGoal(player: Player, goal: Goal) {
        if (cache[player, goal.id] == null) return
        persist(player, goal.id, GoalProgress())
    }

    fun removeGoal(player: Player, goal: Goal) {
        cache.remove(player, goal.id)
        player.launchWrite { store.remove(player, goal.id) }
    }

    private fun inProgress(player: Player) = goals.filter { cache[player, it.id]?.completed == false }

    fun openConditions(player: Player): List<GoalCondition> = inProgress(player).flatMap { goal ->
        val progress = cache[player, goal.id]?.conditions.orEmpty()
        goal.conditions.filterIndexed { i, condition -> !condition.isMet(progress[i] ?: ConditionProgress()) }
    }

    fun recordFact(player: Player, kind: FactKind, value: String = "true", amount: Int = 1) = // true default value for one-off facts
        recordFactAny(player, kind, listOf(value), amount)

    fun recordFactAny(player: Player, kind: FactKind, values: Collection<String>, amount: Int = 1, context: FactContext = FactContext.NONE) {
        if (values.isEmpty()) return
        inProgress(player).forEach { goal -> applyFactAny(player, goal, kind, values, amount, context) }
    }

    private fun applyFactAny(player: Player, goal: Goal, kind: FactKind, values: Collection<String>, amount: Int, context: FactContext) {
        if (values.none { goal.tracksAny(kind, it) }) return
        updateProgress(player, goal) { progress ->
            val updated = progress.conditions.toMutableMap()
            goal.conditions.forEachIndexed { i, condition ->
                val current = updated[i] ?: ConditionProgress()
                if (condition.isMet(current) || !condition.allows(context)) return@forEachIndexed
                val matched = values.firstOrNull { condition.tracks(kind, it) } ?: return@forEachIndexed
                updated[i] = condition.advance(current, matched, amount)
            }
            progress.copy(conditions = updated)
        }
    }

    // Seeds regions the player is already standing in, since enter events only fire on transitions
    fun seedCurrentRegions(player: Player) {
        GoalRegions.at(player.location).forEach { recordFact(player, FactKind.REGION_ENTER, it) }
    }

    fun updateProgress(player: Player, goal: Goal, update: (GoalProgress) -> GoalProgress) {
        val current = cache[player, goal.id] ?: return
        if (current.completed) return
        val updated = update(current)
        if (updated == current) return
        if (goal.validate(updated) && isUnlocked(player, goal)) complete(player, goal, updated)
        else persist(player, goal.id, updated)
    }

    // Store progress on db
    private fun persist(player: Player, goalId: String, progress: GoalProgress) {
        cache[player, goalId] = progress
        player.launchWrite { store[player, goalId] = progress }
    }
}
