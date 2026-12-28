package com.mineinabyss.features.goals

import com.mineinabyss.features.helpers.player
import com.mineinabyss.geary.actions.Action
import com.mineinabyss.geary.actions.ActionGroupContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.bukkit.entity.Player
import org.bukkit.event.HandlerList
import org.bukkit.event.player.PlayerEvent

@Serializable
@SerialName("mineinabyss:fire_geary_action")
@JvmInline
value class FireGearyActionAction(val id: String) : Action {
    override fun ActionGroupContext.execute() {
        PlayerGearyActionEvent(player ?: return, id).callEvent()
    }
}

class PlayerGearyActionEvent(player: Player, val id: String) : PlayerEvent(player) {
    override fun getHandlers(): HandlerList = handlerList

    companion object {
        @JvmStatic
        val handlerList = HandlerList()
    }
}
