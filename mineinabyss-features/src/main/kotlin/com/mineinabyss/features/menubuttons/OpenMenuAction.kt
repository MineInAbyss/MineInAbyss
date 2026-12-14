package com.mineinabyss.features.menubuttons

import com.mineinabyss.features.helpers.player
import com.mineinabyss.geary.actions.Action
import com.mineinabyss.geary.actions.ActionGroupContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.bukkit.inventory.MenuType
import org.bukkit.inventory.view.builder.LocationInventoryViewBuilder

@Serializable
@SerialName("mineinabyss:open_menu")
@JvmInline
value class OpenMenuAction(val menu: Menu) : Action {
    enum class Menu(val type: MenuType.Typed<*, out LocationInventoryViewBuilder<*>>) {
        CRAFTING(MenuType.CRAFTING),
        SMITHING(MenuType.SMITHING),
    }

    override fun ActionGroupContext.execute() {
        val player = player ?: return
        menu.type.builder().checkReachable(false).build(player).open()
    }
}
