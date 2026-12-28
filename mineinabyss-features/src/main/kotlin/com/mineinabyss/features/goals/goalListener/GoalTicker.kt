package com.mineinabyss.features.goals.goalListener

import com.mineinabyss.dependencies.get
import com.mineinabyss.features.goals.CheckpointCondition
import com.mineinabyss.features.goals.EquipCondition
import com.mineinabyss.features.goals.FactKind
import com.mineinabyss.features.goals.FindCorpsesCondition
import com.mineinabyss.features.goals.GoalRegions
import com.mineinabyss.features.goals.SurviveNearCondition
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.features.respawn.RespawnCheckpoint
import com.mineinabyss.geary.papermc.gearyPaper
import com.mineinabyss.geary.papermc.spawning.SpawningFeature
import com.mineinabyss.geary.papermc.spawning.spread_spawn.SpreadSpawnRepository
import com.mineinabyss.geary.papermc.tracking.entities.toGearyOrNull
import com.mineinabyss.geary.papermc.tracking.items.inventory.toGeary
import com.mineinabyss.geary.prefabs.PrefabKey
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import java.util.*

class GoalTicker(private val repository: GoalRepository) : Listener {
    private val lastRegions = HashMap<UUID, Set<String>>()
    private val secondsNear = HashMap<UUID, Map<String, Int>>()

    @EventHandler
    fun PlayerQuitEvent.onQuit() {
        lastRegions -= player.uniqueId
        secondsNear -= player.uniqueId
    }

    fun tickRegions() = Bukkit.getOnlinePlayers().forEach { player ->
        if (!repository.isLoaded(player)) return@forEach
        val regions = GoalRegions.at(player.location)
        val previous = lastRegions.put(player.uniqueId, regions).orEmpty()
        (regions - previous).forEach { repository.recordFact(player, FactKind.REGION_ENTER, it) }
    }

    suspend fun tickSecond() = Bukkit.getOnlinePlayers().toList().forEach { player ->
        if (!player.isOnline) return@forEach
        val open = repository.openConditions(player)
        if (open.any { it is CheckpointCondition }) checkCheckpoint(player)
        checkMobsNear(player, open.filterIsInstance<SurviveNearCondition>())

        val corpses = open.filterIsInstance<FindCorpsesCondition>()
        if (corpses.isEmpty() && open.none { it is EquipCondition }) return@forEach
        val equipped = player.equippedFactIds()
        repository.recordFactAny(player, FactKind.EQUIP, equipped)
        corpses.filter { it.items.any(equipped::contains) }.forEach { findCorpses(player, it) }
    }

    private fun checkCheckpoint(player: Player) {
        val checkpoint = player.toGearyOrNull()?.get<RespawnCheckpoint>() ?: return
        repository.recordFact(player, FactKind.CHECKPOINT, checkpoint.id)
    }

    private fun checkMobsNear(player: Player, conditions: List<SurviveNearCondition>) {
        val before = secondsNear.remove(player.uniqueId).orEmpty()
        if (conditions.isEmpty()) return
        val now = conditions.associate { it.fact to if (player.isNear(it)) (before[it.fact] ?: 0) + 1 else 0 }
        secondsNear[player.uniqueId] = now
        now.forEach { (fact, seconds) -> repository.recordFact(player, FactKind.NEAR_MOB, fact, seconds) }
    }

    private fun Player.isNear(condition: SurviveNearCondition) = !isDead && gameMode != GameMode.SPECTATOR &&
        location.getNearbyLivingEntities(condition.radius).any { mob -> !mob.isDead && mob.killFactIds().any(condition.mobs::contains) }

    private suspend fun findCorpses(player: Player, condition: FindCorpsesCondition) {
        val spawns = gearyPaper.features.getOrNull(SpawningFeature)?.get<SpreadSpawnRepository>() ?: return
        spawns.getSpawnsNear(player.location, condition.radius)
            .filter { it.stored.category == condition.corpse }
            .forEach { repository.recordFact(player, FactKind.FIND_CORPSE, condition.fact("${it.location.blockX},${it.location.blockY},${it.location.blockZ}")) }
    }
}

private fun Player.equippedFactIds(): Set<String> = buildSet {
    (inventory.armorContents.toList() + inventory.itemInOffHand).forEach { item -> item?.takeUnless { it.isEmpty }?.let { addAll(it.itemFactIds(world)) } }
    inventory.toGeary()?.passiveItems?.forEach { item -> item?.prefabs?.forEach { prefab -> prefab.get<PrefabKey>()?.let { add(it.full) } } }
}
