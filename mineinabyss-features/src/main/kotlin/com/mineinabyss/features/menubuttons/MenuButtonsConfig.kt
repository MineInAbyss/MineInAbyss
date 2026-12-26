package com.mineinabyss.features.menubuttons

import com.mineinabyss.geary.actions.Tasks
import com.mineinabyss.idofront.serialization.SerializableItemStack
import kotlinx.serialization.Serializable

enum class MenuButtonSlot(val menuSlot: Int) {
    RESULT(0), TOP_LEFT(1), TOP_RIGHT(2), BOTTOM_LEFT(3), BOTTOM_RIGHT(4);

    companion object {
        fun at(menuSlot: Int) = entries.firstOrNull { it.menuSlot == menuSlot }
    }
}

/**
 * @property actions a button without any does nothing
 * @property rightClickActions right clicks run [actions] when this is left out
 */
@Serializable
class MenuButton(
    val item: SerializableItemStack,
    val actions: Tasks? = null,
    val rightClickActions: Tasks? = null,
)

@Serializable
class MenuButtonsConfig(
    val buttons: Map<MenuButtonSlot, MenuButton> = emptyMap(),
)
