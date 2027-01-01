package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.overlay.PlaneElement

/** Turned by scrolling over it, or with the mouse from one click on it to the next */
interface TurnableElement : PlaneElement {
    fun rotate(degrees: Float)
}
