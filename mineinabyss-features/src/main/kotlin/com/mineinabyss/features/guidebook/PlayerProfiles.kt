package com.mineinabyss.features.guidebook

import com.mineinabyss.components.playerprofile.PlayerProfile
import com.mineinabyss.features.dialogs.runtime.lock
import com.mineinabyss.features.dialogs.runtime.unlock
import com.mineinabyss.features.dialogs.runtime.unlocks
import com.mineinabyss.features.guidebook.config.ProfileBackground
import com.mineinabyss.geary.papermc.tracking.entities.toGeary
import com.mineinabyss.geary.serialization.setPersisting
import org.bukkit.entity.Player

val Player.profile get() = toGeary().get<PlayerProfile>() ?: PlayerProfile()

fun Player.editProfile(edit: PlayerProfile.() -> PlayerProfile) = toGeary().setPersisting(profile.edit())

private val ProfileBackground.unlockKey get() = "background:$id"

fun Player.hasUnlocked(background: ProfileBackground) = !background.isLocked || background.unlockKey in unlocks

/** @return Whether the player can use it from now on and could not before */
fun Player.unlock(background: ProfileBackground): Boolean {
    val isNew = !hasUnlocked(background)
    unlock(background.unlockKey)
    return isNew
}

/** @return Whether the player has it now, it is free when they already had it */
fun Player.buy(background: ProfileBackground): Boolean {
    if (hasUnlocked(background)) return true
    val paid = background.cost?.take(this) == true
    if (paid) unlock(background)
    return paid
}

fun Player.lock(background: ProfileBackground) {
    lock(background.unlockKey)
    if (!hasUnlocked(background) && profile.background == background.id) editProfile { copy(background = PlayerProfile().background) }
}
