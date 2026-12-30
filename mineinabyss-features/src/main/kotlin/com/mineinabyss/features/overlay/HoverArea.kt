package com.mineinabyss.features.overlay

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/** Makes something in the page's own art respond to the cursor, and draws nothing itself */
class HoverArea(
    id: String,
    override val hitBox: Box,
    override val backdrop: Boolean = false,
    override val label: String? = null,
    override val onClick: (() -> Unit)? = null,
    tooltip: (() -> List<Component>)? = null,
) : PlaneElement {
    override val tooltip = tooltip ?: super.tooltip
    override val key = "area:$id"
    override val x get() = hitBox.x
    override val y get() = hitBox.y
    override val width get() = hitBox.w
    override val height get() = hitBox.h

    override fun spawn(player: Player, view: PlaneView) {}
    override fun adopt(old: PlaneElement, view: PlaneView) = false
    override fun remove() {}
}
