package com.mineinabyss.features.overlay

import com.mineinabyss.idofront.spawning.spawn
import net.kyori.adventure.text.Component
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay

internal val TRANSPARENT = Color.fromARGB(0, 0, 0, 0)

internal fun Location.spawnText(viewer: Player, text: Component, configure: TextDisplay.() -> Unit): TextDisplay = spawn<TextDisplay> {
    text(text)
    isShadowed = false
    isSeeThrough = false
    isDefaultBackground = false
    backgroundColor = TRANSPARENT
    billboard = Display.Billboard.CENTER
    brightness = Display.Brightness(15, 15)
    isPersistent = false
    isVisibleByDefault = false
    configure()
}.shownTo(viewer)
