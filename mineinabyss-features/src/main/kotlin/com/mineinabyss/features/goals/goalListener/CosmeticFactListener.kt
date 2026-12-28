package com.mineinabyss.features.goals.goalListener

import com.hibiscusmc.hmccosmetics.api.events.PlayerCosmeticPostEquipEvent
import com.mineinabyss.features.cosmetics.EmptyBackpackCosmetic
import com.mineinabyss.features.goals.FactKind
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.features.helpers.cosmeticUser
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

class CosmeticFactListener(private val repository: GoalRepository) : Listener {
    @EventHandler
    fun PlayerCosmeticPostEquipEvent.onEquip() {
        val player = user.player ?: return
        if (player.cosmeticUser !== user || cosmetic === EmptyBackpackCosmetic) return
        repository.recordFact(player, FactKind.EQUIP_COSMETIC, cosmetic.id)
    }
}
