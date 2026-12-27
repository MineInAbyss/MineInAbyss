package com.mineinabyss.features.advancements.menu.ui

import net.kyori.adventure.text.Component
import org.bukkit.Color
import org.bukkit.entity.TextDisplay


class Element(private val display: TextDisplay) {
    var x = 0.0
    var y = 0.0
    var z = 0.0
    var scale = 1.0
    var text: Component = Component.empty()
    var background: Color = TRANSPARENT

    private var sentX = Double.NaN
    private var sentY = Double.NaN
    private var sentZ = Double.NaN
    private var sentScale = Double.NaN
    private var sentText: Component? = null
    private var sentBackground: Color? = null

    fun apply() {
        if (text != sentText) {
            display.text(text)
            sentText = text
        }
        if (background != sentBackground) {
            display.backgroundColor = background
            sentBackground = background
        }
        if (x != sentX || y != sentY || z != sentZ || scale != sentScale) {
            val t = display.transformation
            t.translation.set(x.toFloat(), y.toFloat(), z.toFloat())
            t.scale.set(scale.toFloat(), scale.toFloat(), 1f)
            display.interpolationDuration = 0
            display.interpolationDelay = 0
            display.transformation = t
            sentX = x
            sentY = y
            sentZ = z
            sentScale = scale
        }
    }

    fun remove() = display.remove()

    companion object {
        val TRANSPARENT: Color = Color.fromARGB(0, 0, 0, 0)
    }
}
