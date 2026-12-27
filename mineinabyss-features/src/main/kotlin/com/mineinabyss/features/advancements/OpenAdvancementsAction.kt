package com.mineinabyss.features.advancements

import com.mineinabyss.features.advancements.map.AdvancementMapMenu
import com.mineinabyss.features.helpers.loaded
import com.mineinabyss.features.helpers.player
import com.mineinabyss.geary.actions.Action
import com.mineinabyss.geary.actions.ActionGroupContext
import com.mineinabyss.idofront.messaging.error
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("mineinabyss:open_advancements")
class OpenAdvancementsAction : Action {
    override fun ActionGroupContext.execute() {
        val player = player ?: return
        val map = loaded<AdvancementMapMenu>(AdvancementsFeature) ?: return player.error("Advancements are not available yet")
        map.open(player)
    }
}
