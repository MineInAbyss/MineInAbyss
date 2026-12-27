package com.mineinabyss.features.advancements.menu.ui

import org.bukkit.Location
import org.bukkit.Sound
import org.bukkit.entity.Player

class MenuSounds(private val owner: Player, private val listener: Location) {
    fun hover() = owner.playSound(listener, Sound.UI_BUTTON_CLICK, 0.3f, 2f)

    fun click() = owner.playSound(listener, Sound.UI_BUTTON_CLICK, 1f, 1f)
}
