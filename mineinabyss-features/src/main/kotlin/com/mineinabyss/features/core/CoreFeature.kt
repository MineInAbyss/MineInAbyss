package com.mineinabyss.features.core

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.dependencies.addCloseable
import com.mineinabyss.dependencies.get
import com.mineinabyss.dependencies.module
import com.mineinabyss.dependencies.new
import com.mineinabyss.dependencies.single
import com.mineinabyss.features.core.signsearch.SignInspector
import com.mineinabyss.features.core.signsearch.SignSearch
import com.mineinabyss.features.core.signsearch.signSearchCommands
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.mainCommand
import com.mineinabyss.idofront.features.plugin
import com.mineinabyss.idofront.features.task
import com.mineinabyss.idofront.plugin.Plugins
import com.mineinabyss.idofront.time.ticks
import com.mineinabyss.idofront.textcomponents.miniMsg
import com.nisovin.shopkeepers.api.ShopkeepersAPI
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.coroutines.delay
import kotlinx.serialization.Transient
import org.bukkit.Bukkit
import java.net.URI

val CoreFeature = module("core") {
    val config = get<AbyssFeatureConfig>().core
    require(config.enabled) { "Core feature is disabled" }

    listeners(new(::CoreListener), new(::PreventSignEditListener))
    if (Plugins.isEnabled("Shopkeepers")) {
        listeners(new(::ShopkeepersHookListener))
        // Geary loads prefabs one tick after enabling, so refreshing shop items earlier finds no prefabs
        task(plugin.launch {
            delay(2.ticks)
            ShopkeepersAPI.updateItems()
        })
    }

    if (Plugins.isEnabled("CoreProtect")) {
        val signInspector = SignInspector()
        single { signInspector }
        listeners(signInspector)
    }

    config.serverLinks.forEach {
        Bukkit.getServerLinks().addLink(it.displayName, it.url)
    }

    val signSearch = SignSearch()
    single { signSearch }
    addCloseable { signSearch.cancel() }
}.mainCommand {
    signSearchCommands()
}

@Serializable
data class CoreFeatureConfig(
    val enabled: Boolean = false,
    val waterfallDamageMultiplier: Double = 0.5,
    val waterfallMoveMultiplier: Double = 0.15,
    val bubbleColumnDamageMultiplier: Double = 2.0,
    val bubbleColumnBreathMultiplier: Int = 2,
    val serverLinks: List<ServerLink> = emptyList(),
) {
    @Serializable
    data class ServerLink(@SerialName("displayName") private val _displayName: String, @SerialName("url") private val _url: String) {
        @Transient
        val url: URI = URI.create(_url)

        @Transient
        val displayName = _displayName.miniMsg()
    }
}
