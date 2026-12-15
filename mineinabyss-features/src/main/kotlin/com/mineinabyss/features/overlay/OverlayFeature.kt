package com.mineinabyss.features.overlay

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.mineinabyss.dependencies.addCloseable
import com.mineinabyss.dependencies.get
import com.mineinabyss.dependencies.gets
import com.mineinabyss.dependencies.module
import com.mineinabyss.features.helpers.generatedConfig
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.requirePlugins

val OverlayFeature = module("overlay") {
    requirePlugins("Emojy")
    generatedConfig("overlay.yml", Yaml(configuration = YamlConfiguration(strictMode = true)), OverlayConfig())
    // A strict config only fails when read, so read it now to fail the feature on load rather than on every open
    get<OverlayConfig>()
    listeners(OverlayListener)
    addCloseable { Overlays.closeAll() }
}.gets<OverlayConfig>()
