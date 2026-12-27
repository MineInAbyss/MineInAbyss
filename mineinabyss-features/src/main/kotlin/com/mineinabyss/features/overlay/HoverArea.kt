package com.mineinabyss.features.overlay

import net.kyori.adventure.text.Component
import org.bukkit.entity.Player

/** Gives something in the page's own art a tooltip, and draws nothing itself */
class HoverArea(
    id: String,
    override val hitBox: Box,
    override val tooltip: () -> List<Component>,
) : PlaneElement {
    override val key = "area:$id"
    override val x get() = hitBox.x
    override val y get() = hitBox.y
    override val width get() = hitBox.w
    override val height get() = hitBox.h

    override fun spawn(player: Player, view: PlaneView) {}
    override fun adopt(old: PlaneElement, view: PlaneView) = false
    override fun remove() {}
}
