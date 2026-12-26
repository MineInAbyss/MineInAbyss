package com.mineinabyss.features.whistle

import com.mineinabyss.features.helpers.loaded
import com.mineinabyss.features.helpers.player
import com.mineinabyss.geary.actions.Action
import com.mineinabyss.geary.actions.ActionGroupContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("mineinabyss:take_whistle")
class TakeWhistleAction : Action {
    override fun ActionGroupContext.execute() {
        loaded<WhistlesModule>(WhistleFeature)?.takeOrPutBack(player ?: return)
    }
}

@Serializable
@SerialName("mineinabyss:swap_whistle")
class SwapWhistleAction : Action {
    override fun ActionGroupContext.execute() {
        loaded<WhistlesModule>(WhistleFeature)?.swap(player ?: return)
    }
}
