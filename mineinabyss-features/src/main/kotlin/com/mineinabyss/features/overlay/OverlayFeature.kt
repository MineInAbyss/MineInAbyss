package com.mineinabyss.features.overlay

import com.mineinabyss.dependencies.addCloseable
import com.mineinabyss.dependencies.module
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.requirePlugins

val OverlayFeature = module("overlay") {
    requirePlugins("Emojy")
    listeners(OverlayListener)
    addCloseable { Overlays.closeAll() }
}
