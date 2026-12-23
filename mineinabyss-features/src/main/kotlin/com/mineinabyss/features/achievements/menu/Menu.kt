package com.mineinabyss.features.achievements.menu

import com.mineinabyss.features.achievements.display.DisplaySpawner
import com.mineinabyss.features.achievements.menu.map.Tooltip
import com.mineinabyss.features.achievements.menu.page.PageMap
import com.mineinabyss.features.achievements.menu.rig.Cursor
import com.mineinabyss.features.achievements.menu.rig.MenuRig
import com.mineinabyss.features.achievements.menu.ui.Element
import com.mineinabyss.features.achievements.menu.ui.MenuSounds
import com.mineinabyss.features.achievements.menu.ui.cornerMarks
import com.mineinabyss.features.achievements.progress.NodeState
import com.mineinabyss.features.achievements.progress.PlayerProgress
import org.bukkit.Input
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay
import org.bukkit.plugin.Plugin


class Menu(
    private val plugin: Plugin,
    val owner: Player,
    private val rig: MenuRig,
    private val spawner: DisplaySpawner,
    private val progress: PlayerProgress,
    private val setCompleted: ((id: String, completed: Boolean) -> Unit)?,
    createMap: (newDisplay: () -> TextDisplay) -> PageMap,
) {
    var input: Input? = null

    private val map = createMap(::newDisplay)
    private val sounds = MenuSounds(owner, rig.camera.location)
    private var ticksUntilInventoryHidden = 0
    private var ticksUntilHudRefresh = HUD_REFRESH_TICKS

    private val cursor = Cursor(rig.camera, owner, rig::turnPlayer)
    private val corners = cornerMarks(::newElement)
    private val tooltip = Tooltip(newElement())

    private val elements = listOf(tooltip.element) //+ corners

    private val task = plugin.server.scheduler.runTaskTimer(
        plugin,
        Runnable { tick() },
        0L,
        1L
    )

    fun close() {
        task.cancel()
        map.remove()
        elements.forEach { it.remove() }
        rig.close()
    }

    fun hideInventorySoon() {
        ticksUntilInventoryHidden = 2
    }

    fun scroll(notches: Int) = map.scroll(notches)

    fun click() {
        if (map.click()) sounds.click() else setHovered(completed = true)
    }

    fun rightClick() = setHovered(completed = false)

    private fun setHovered(completed: Boolean) {
        val node = map.hovered ?: return
        if (setCompleted == null || completed == (progress.stateOf(node) == NodeState.COMPLETED)) return
        sounds.click()
        setCompleted(node.id, completed)
    }

    private fun newDisplay() = spawner.spawnMenuText(owner, rig.planeCenter, plugin)

    private fun newElement() = Element(newDisplay())

    private fun tick() {
        if (ticksUntilInventoryHidden > 0 && --ticksUntilInventoryHidden == 0) rig.hideInventory()
        if (--ticksUntilHudRefresh == 0) {
            rig.refreshHiddenHud()
            ticksUntilHudRefresh = HUD_REFRESH_TICKS
        }
        cursor.update()
        updateMap()
        elements.forEach { it.apply() }
    }

    private fun updateMap() {
        val previous = map.hovered
        map.update(cursor, input, progress)
        val node = map.hovered
        if (node != null && node != previous) sounds.hover()

        if (node == null) tooltip.hide() else tooltip.show(
            node,
            map.boxOf(node),
            progress
        )
    }

    private companion object {
        const val HUD_REFRESH_TICKS = 20
    }
}