package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.overlay.PlaneElement
import org.bukkit.Location

/** Turned by scrolling over it, or with the mouse from one click on it to the next */
interface TurnableElement : PlaneElement {
    fun rotate(degrees: Float)
}

/** Upright and turned from facing the eye by [degrees] */
internal fun Location.turnedFrom(eye: Location, degrees: Float) = apply {
    direction = eye.toVector().subtract(toVector()).setY(0)
    yaw += degrees
    pitch = 0f
}
