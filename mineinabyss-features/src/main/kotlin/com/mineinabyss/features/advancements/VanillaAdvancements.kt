package com.mineinabyss.features.advancements

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.features.advancements.map.AdvancementMapConfig
import com.mineinabyss.features.advancements.map.MapNode
import com.mineinabyss.features.advancements.map.NodeFrame
import com.mineinabyss.idofront.time.ticks
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.event.server.ServerResourcesReloadedEvent
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.bukkit.Bukkit
import org.bukkit.NamespacedKey
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.inventory.ItemType

/**
 * The toasts hang under a root without a display, which keeps them out of the vanilla advancement screen.
 * That screen gets one empty tab, for [AdvancementScreenRedirect]
 */
class VanillaAdvancements(private val config: AdvancementsConfig, map: AdvancementMapConfig) : Listener {
    private val nodes = map.pages.values.flatMap { it.nodes.toList() }.toMap()

    fun register() {
        val missing = definitions().filterKeys { Bukkit.getAdvancement(it) == null }.ifEmpty { return }
        // Persisting would write them to the world's bukkit datapack, which then wins over later changes
        Bukkit.getUnsafe().loadAdvancements(missing.mapValues { (_, json) -> json.toString() }, false)
    }

    // Reloading datapacks drops everything that was not loaded from one
    @EventHandler
    fun ServerResourcesReloadedEvent.onReload() = register()

    // The client shows no toast for what the first packet after joining lists as done
    fun award(player: Player, id: String) {
        val toast = Bukkit.getAdvancement(keyOf(id)) ?: return
        abyss.launch {
            delay(TOAST_DELAY)
            if (player.isConnected) player.getAdvancementProgress(toast).awardCriteria(CRITERION)
        }
    }

    fun revoke(player: Player, id: String) {
        val toast = Bukkit.getAdvancement(keyOf(id)) ?: return
        player.getAdvancementProgress(toast).revokeCriteria(CRITERION)
    }

    private fun definitions() = buildMap {
        put(ROOT, definition())
        config.advancements.forEach { put(keyOf(it.id), toast(it)) }
        // A hidden advancement that is not done draws nothing in its tab, and the done one below it is what makes the server send it
        put(EMPTY_TAB, emptyTab())
        put(keyOf("empty_tab/shown"), definition(EMPTY_TAB, criterion = "joined", trigger = "minecraft:tick"))
    }

    private fun toast(advancement: Advancement) = definition(ROOT) {
        val node = nodes[advancement.id]
        put("icon", icon(node))
        put("title", advancement.name)
        put("description", advancement.description)
        put("frame", when (node?.frame) {
            NodeFrame.MILESTONE -> "challenge"
            NodeFrame.SPECIAL -> "goal"
            else -> "task"
        })
        put("announce_to_chat", false)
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
        criterion: String = CRITERION,
        trigger: String = "minecraft:impossible",
        display: (JsonObjectBuilder.() -> Unit)? = null,
    ) = buildJsonObject {
        parent?.let { put("parent", it.asString()) }
        display?.let { putJsonObject("display", it) }
        putJsonObject("criteria") { putJsonObject(criterion) { put("trigger", trigger) } }
    }

    private fun icon(node: MapNode?): JsonObject {
        val item = node?.item?.toItemStackOrNull()
        return buildJsonObject {
            put("id", (item?.type?.key ?: ItemType.PAPER.key).asString())
            item?.getData(DataComponentTypes.ITEM_MODEL)?.let { putJsonObject("components") { put("minecraft:item_model", it.asString()) } }
        }
    }

    private companion object {
        const val CRITERION = "completed"
        val TOAST_DELAY = 5.ticks
        val ROOT = keyOf("root")
        val EMPTY_TAB = keyOf("empty_tab")

        fun keyOf(id: String) = NamespacedKey("miav", id)
    }
}
