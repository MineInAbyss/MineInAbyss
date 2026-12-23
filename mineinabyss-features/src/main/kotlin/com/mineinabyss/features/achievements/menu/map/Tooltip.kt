package com.mineinabyss.features.achievements.menu.map

import com.mineinabyss.features.achievements.menu.map.nodes.Node
import com.mineinabyss.features.achievements.menu.ui.Box
import com.mineinabyss.features.achievements.menu.ui.Element
import com.mineinabyss.features.achievements.menu.ui.Layer
import com.mineinabyss.features.achievements.progress.NodeState
import com.mineinabyss.features.achievements.progress.PlayerProgress
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Color

class Tooltip(val element: Element) {
    init {
        element.background = BACKGROUND
        element.z = Layer.TOOLTIP
        hide()
    }

    fun show(node: Node, anchor: Box, progress: PlayerProgress) {
        val lines = buildList {
            add(Component.text(node.title, NamedTextColor.WHITE))
            if (node.description.isNotBlank()) add(Component.text(node.description, NamedTextColor.GRAY))
            if (progress.stateOf(node) != NodeState.COMPLETED) addAll(countsOf(node, progress))
        }
        element.text = Component.join(JoinConfiguration.newlines(), lines)
        element.x = anchor.centerX
        element.y = anchor.top + GAP
        element.scale = SCALE
    }

    private fun countsOf(node: Node, progress: PlayerProgress) = node.requirements.filter { it.target > 1 }.map {
        val count = "${progress.count(node, it)}/${it.target}"
        Component.text(if (node.requirements.size == 1) count else "${it.description} $count", NamedTextColor.WHITE)
    }

    fun hide() {
        element.scale = 0.0
    }

    private companion object {
        const val GAP = 0.04
        const val SCALE = 0.4
        val BACKGROUND: Color = Color.fromARGB(0xB0, 0x10, 0x08, 0x18)
    }
}
