package com.mineinabyss.features.custom_hud

import com.mineinabyss.dependencies.*
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.requirePlugins
import com.mineinabyss.packy.components.packyData
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

val CustomHudFeature = module("custom-hud") {
    val backgroundLayout: String = "backgrounds" //TODO move to config
    val customHudTemplate: String = "custom_hud"
    requirePlugins("MythicHUD", "Packy")
    require(get<AbyssFeatureConfig>().customHud.enabled) { "Custom HUD feature is disabled" }

    val suppressed = ConcurrentHashMap.newKeySet<UUID>()
    val hud = object : CustomHudModule {
        override fun customHudEnabled(player: Player): Boolean = customHudTemplate in player.packyData.enabledPackIds

        override fun isSuppressed(player: Player) = player.uniqueId in suppressed

        /**
         * removeLayout saves the toggle to the player, so a crash mid session would keep the HUD off.
         * Rebuilding from the saved layouts while CustomHudListener cancels every add leaves that data untouched
         */
        override fun suppress(player: Player, hidden: Boolean) {
            val changed = if (hidden) customHudEnabled(player) && suppressed.add(player.uniqueId) else suppressed.remove(player.uniqueId)
            // The client throws on a name update for a boss bar it never got, and an uninitialized holder never sent its bar
            if (changed) player.hudHolder?.takeIf { it.isInitialized }?.reloadLayouts()
        }
    }
    single<CustomHudModule> { hud }

    listeners(new(::CustomHudListener))
    addCloseable { suppressed.mapNotNull(Bukkit::getPlayer).forEach { hud.suppress(it, false) } }
}.gets<CustomHudModule>()

interface CustomHudModule {
    fun customHudEnabled(player: Player): Boolean
    fun isSuppressed(player: Player): Boolean
    fun suppress(player: Player, hidden: Boolean)
}
