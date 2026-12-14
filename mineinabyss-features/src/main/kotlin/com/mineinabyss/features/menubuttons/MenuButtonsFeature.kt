package com.mineinabyss.features.menubuttons

import com.mineinabyss.dependencies.addCloseable
import com.mineinabyss.dependencies.get
import com.mineinabyss.dependencies.module
import com.mineinabyss.dependencies.single
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.features.helpers.reportReload
import com.mineinabyss.geary.papermc.PrefabLoading
import com.mineinabyss.idofront.features.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import org.bukkit.Bukkit
import org.bukkit.plugin.java.JavaPlugin
import kotlin.io.path.div
import kotlin.time.Duration.Companion.seconds

val MenuButtonsFeature = module("menuButtons") {
    require(get<AbyssFeatureConfig>().menuButtons.enabled) { "Menu buttons feature is disabled" }

    val path = plugin.dataPath / "menuButtons.yml"
    val buttons by single { MenuButtons(path) }
    val packets = MenuButtonsPackets(plugin as JavaPlugin, buttons)
    listeners(MenuButtonsListener(buttons, packets))
    packets.register()
    addCloseable {
        packets.unregister()
        buttons.clear()
        Bukkit.getOnlinePlayers().forEach(buttons::resend)
    }

    launch {
        var load = PrefabLoading.awaitLoaded()
        load.await()
        buttons.reload()
        // A full prefab reload swaps in a new future
        while (true) {
            delay(1.seconds)
            if (PrefabLoading.awaitLoaded() === load) continue
            load = PrefabLoading.awaitLoaded()
            load.await()
            buttons.refresh()
        }
    }
}.mainCommand {
    "menubuttons" {
        permission = "mineinabyss.menubuttons"
        "reload" {
            executes {
                val buttons = get<MenuButtons>()
                sender.reportReload("menu buttons", buttons.count, if (buttons.reload()) 0 else 1)
            }
        }
    }
}
