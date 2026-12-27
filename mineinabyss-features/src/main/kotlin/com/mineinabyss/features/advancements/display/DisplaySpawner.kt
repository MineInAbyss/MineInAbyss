package com.mineinabyss.features.advancements.display

import com.mineinabyss.features.advancements.menu.ui.Element
import org.bukkit.Location
import org.bukkit.attribute.Attribute
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Display
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin

class DisplaySpawner {

    fun spawnMenuText(player: Player, loc: Location, plugin: Plugin) : TextDisplay {
        val world = player.world
        val display = world.spawn(loc, TextDisplay::class.java, {
            it.isVisibleByDefault = false;
            it.isPersistent = false;
            it.brightness = Display.Brightness(15, 15)
            it.backgroundColor = Element.TRANSPARENT
        })
        player.showEntity(plugin, display)
        return display;
    }

    fun spawnItemDisplay(player: Player, loc: Location,  plugin: Plugin, visible: Boolean = true) : ItemDisplay {
        val world = player.world
        val display = world.spawn(loc, ItemDisplay::class.java, {
            it.isVisibleByDefault = false;
            it.isPersistent = false;
        })
        if (visible) player.showEntity(plugin, display)
        return display;
    }

    fun spawnCamera(player: Player, eye: Location, plugin: Plugin) : ArmorStand {
        val feet = eye.clone().subtract(0.0, player.eyeHeight, 0.0)
        val camera = player.world.spawn(feet, ArmorStand::class.java, {
            it.isVisibleByDefault = false;
            it.isPersistent = false;
            it.isInvisible = true
            it.isInvulnerable = true
            it.setGravity(false)
            it.setRotation(eye.yaw, eye.pitch)
            it.getAttribute(Attribute.CAMERA_DISTANCE)?.baseValue = 0.0
            it.getAttribute(Attribute.SCALE)?.baseValue = player.eyeHeight / it.eyeHeight
        })
        player.showEntity(plugin, camera)
        return camera;
    }

    fun spawnClickCatcher(player: Player, center: Location, plugin: Plugin) : Interaction {
        val size = 1f
        val bottom = center.clone().subtract(0.0, size / 2.0, 0.0)
        val catcher = player.world.spawn(bottom, Interaction::class.java, {
            it.isVisibleByDefault = false;
            it.isPersistent = false;
            it.interactionWidth = size
            it.interactionHeight = size
        })
        player.showEntity(plugin, catcher)
        return catcher;
    }
}