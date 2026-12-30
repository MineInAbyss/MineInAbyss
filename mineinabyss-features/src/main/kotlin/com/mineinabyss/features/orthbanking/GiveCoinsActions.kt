package com.mineinabyss.features.orthbanking

import com.mineinabyss.components.editPlayerData
import com.mineinabyss.features.helpers.player
import com.mineinabyss.geary.actions.Action
import com.mineinabyss.geary.actions.ActionGroupContext
import com.mineinabyss.idofront.messaging.success
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("mineinabyss:give_orth_coins")
@JvmInline
value class GiveOrthCoinsAction(val amount: Int) : Action {
    init {
        require(amount > 0) { "give_orth_coins needs an amount above 0" }
    }

    override fun ActionGroupContext.execute() {
        val player = player ?: return
        player.editPlayerData { orthCoinsHeld += amount }
        player.success("Orth Coins received: $amount")
    }
}

@Serializable
@SerialName("mineinabyss:give_mitty_tokens")
@JvmInline
value class GiveMittyTokensAction(val amount: Int) : Action {
    init {
        require(amount > 0) { "give_mitty_tokens needs an amount above 0" }
    }

    override fun ActionGroupContext.execute() {
        val player = player ?: return
        player.editPlayerData { mittyTokensHeld += amount }
        player.success("Mitty Tokens received: $amount")
    }
}
