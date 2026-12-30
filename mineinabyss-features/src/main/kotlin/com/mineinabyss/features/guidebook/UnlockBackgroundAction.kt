package com.mineinabyss.features.guidebook

import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.helpers.loaded
import com.mineinabyss.features.helpers.player
import com.mineinabyss.geary.actions.Action
import com.mineinabyss.geary.actions.ActionGroupContext
import com.mineinabyss.idofront.messaging.success
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("mineinabyss:unlock_background")
@JvmInline
value class UnlockBackgroundAction(val background: String) : Action {
    override fun ActionGroupContext.execute() {
        val player = player ?: return
        val content = loaded<GuideContent>(GuideBookFeature) ?: return abyss.logger.w("Guidebook feature is not loaded, cannot unlock background $background")
        val entry = content.background(background) ?: return abyss.logger.w("Cannot unlock $background, the guidebook has no such background")
        if (player.unlock(entry)) player.success(content.profile.messages.backgroundUnlocked.replace("{name}", entry.name))
    }
}
