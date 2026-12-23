package com.mineinabyss.features.achievements.menu.ui

import net.kyori.adventure.text.Component

fun cornerMarks(newElement: () -> Element): List<Element> =
    listOf(1 to 1, -1 to 1, 1 to -1, -1 to -1).map { (sideX, sideY) ->
        newElement().apply {
            text = Component.text("+")
            x = sideX * (Screen.HALF_WIDTH - 0.15)
            y = if (sideY > 0) Screen.HALF_HEIGHT - 0.3 else -Screen.HALF_HEIGHT + 0.05
        }
    }
