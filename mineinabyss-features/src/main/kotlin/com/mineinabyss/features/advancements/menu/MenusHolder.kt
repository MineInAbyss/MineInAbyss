package com.mineinabyss.features.advancements.menu

import com.mineinabyss.features.advancements.AdvancementManager
import com.mineinabyss.features.advancements.AdvancementsConfig
import com.mineinabyss.features.advancements.display.DisplaySpawner
import com.mineinabyss.features.advancements.menu.map.nodes.toNode
import com.mineinabyss.features.advancements.menu.page.PageFiles
import com.mineinabyss.features.advancements.menu.page.PageMap
import com.mineinabyss.features.advancements.menu.page.PageReveal
import com.mineinabyss.features.advancements.menu.rig.MenuRig
import com.mineinabyss.features.advancements.progress.PlayerProgress
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import kotlin.io.path.div

class MenusHolder(
    private val plugin: Plugin,
    private val config: AdvancementsConfig,
    private val manager: AdvancementManager,
) {
    private val menus = mutableMapOf<Player, Menu>()
    private val displaySpawner = DisplaySpawner()
    private val pageFiles = PageFiles(plugin.dataPath / "achievement_menu")

    fun closeAll() {
        val open = menus.values.toList()
        menus.clear()
        open.forEach { it.close() }
    }

    fun isMenuOpen(player: Player): Boolean {
        return menus.containsKey(player)
    }

    fun getMenu(player: Player): Menu? = menus[player]

    fun tryRemovePlayer(player: Player): Boolean {
        val menu = menus.remove(player) ?: return false
        menu.close()
        return true
    }

    val names get() = if (pageFiles.glyphs["panel"] == null) emptySet() else pageFiles.layout.pages.keys

    private val layeredPage get() = pageFiles.layout.pages.values.find { it.activeCuts.isNotEmpty() }

    val layerCount get() = layeredPage?.let { it.activeCuts.size + 1 } ?: 0

    fun unlocksForLayer(number: Int): List<String>? {
        val first = layeredPage?.let { PageReveal.firstOf(it, number - 1) } ?: return null
        val seen = mutableSetOf<String>()
        val result = mutableListOf<String>()
        fun add(id: String) {
            if (!seen.add(id)) return
            requiresOf(id).forEach(::add)
            result += id
        }
        add(first)
        return result
    }

    private fun requiresOf(id: String) = config.byId(id)?.requires.orEmpty()

    private fun setCompleted(player: Player, id: String, completed: Boolean) {
        val advancement = config.byId(id) ?: return
        if (completed) manager.repository.forceComplete(player, advancement.toGoal()) else manager.revoke(player, advancement)
    }

    fun addMenu(player: Player, name: String, unlockOnClick: Boolean = false) {
        val layout = pageFiles.layout
        val glyphs = pageFiles.glyphs
        val nodes = layout.pages.values.flatMap { it.nodes.keys }.toSet()
            .mapNotNull(config::byId)
            .associate { it.id to it.toNode() }
        menus[player] = Menu(
            plugin,
            player,
            MenuRig.open(player, plugin, displaySpawner),
            displaySpawner,
            PlayerProgress(player, config, manager.repository),
            if (unlockOnClick) ({ id, completed -> setCompleted(player, id, completed) }) else null,
        ) { newDisplay -> PageMap(layout, glyphs, name, nodes, ::requiresOf, newDisplay) }
    }
}