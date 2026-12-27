package com.mineinabyss.features.advancements

import io.papermc.paper.event.server.ServerResourcesReloadedEvent
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener

/** The vanilla advancement screen gets one empty tab, for [AdvancementScreenRedirect] */
class VanillaAdvancements : Listener {
    fun register() {
        val missing = definitions().filterKeys { Bukkit.getAdvancement(it) == null }.ifEmpty { return }
        // Persisting would write them to the world's bukkit datapack, which then wins over later changes
        Bukkit.getUnsafe().loadAdvancements(missing.mapValues { (_, json) -> json.toString() }, false)
    }

    // Reloading datapacks drops everything that was not loaded from one
    @EventHandler
    fun ServerResourcesReloadedEvent.onReload() = register()

    private fun definitions() = buildMap {
        // A hidden advancement that is not done draws nothing in its tab, and the done one below it is what makes the server send it
        put(EMPTY_TAB, emptyTab())
        put(keyOf("empty_tab/shown"), definition(EMPTY_TAB, criterion = "joined", trigger = "minecraft:tick"))
    }

    private fun emptyTab() = definition {
        putJsonObject("icon") { put("id", "minecraft:paper") }
        put("title", "")
        put("description", "")
        // The resource pack makes the window texture transparent
        put("background", "minecraft:gui/advancements/window")
        put("show_toast", false)
        put("announce_to_chat", false)
        put("hidden", true)
    }

    private fun definition(
        parent: NamespacedKey? = null,
        criterion: String = "completed",
        trigger: String = "minecraft:impossible",
        display: (JsonObjectBuilder.() -> Unit)? = null,
    ) = buildJsonObject {
        parent?.let { put("parent", it.asString()) }
        display?.let { putJsonObject("display", it) }
        putJsonObject("criteria") { putJsonObject(criterion) { put("trigger", trigger) } }
    }

    private companion object {
        val EMPTY_TAB = keyOf("empty_tab")

        fun keyOf(id: String) = NamespacedKey("miav", id)
    }
}
