package com.mineinabyss.features.goals.goalListener

import com.mineinabyss.features.goals.FactKind
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.features.goals.ClimbRopeCondition
import com.mineinabyss.staminaclimb.events.PlayerStartClimbEvent
import com.mineinabyss.staminaclimb.rope.FusingPitonListener
import com.mineinabyss.staminaclimb.rope.RopeClimb
import com.mineinabyss.staminaclimb.rope.hangingRope
import com.mineinabyss.staminaclimb.rope.placedPiton
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityMountEvent
import org.bukkit.event.entity.ProjectileLaunchEvent

class ClimbFactListener(private val repository: GoalRepository) : Listener {
    @EventHandler
    fun PlayerStartClimbEvent.onClimb() {
        repository.recordFact(player, FactKind.CLIMB)
    }

    // TODO: proper stamina climb event
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun EntityMountEvent.onGrabRope() {
        val player = entity as? Player ?: return
        val piton = RopeClimb.climberOfMount(mount)?.piton ?: return
        val own = piton.placedPiton?.owner == player.uniqueId && piton.hangingRope?.owner == player.uniqueId
        repository.recordFact(player, FactKind.CLIMB_ROPE, if (own) ClimbRopeCondition.OWN else ClimbRopeCondition.OTHER)
    }

    // TODO: check for hit
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun ProjectileLaunchEvent.onThrowPiton() {
        if (!FusingPitonListener.isThrownPiton(entity)) return
        repository.recordFact(entity.shooter as? Player ?: return, FactKind.THROW_PITON)
    }
}
