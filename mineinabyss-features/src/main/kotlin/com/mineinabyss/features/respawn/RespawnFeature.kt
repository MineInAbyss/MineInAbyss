package com.mineinabyss.features.respawn

import com.mineinabyss.dependencies.get
import com.mineinabyss.dependencies.module
import com.mineinabyss.dependencies.new
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.idofront.features.launch
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.singleConfig
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.seconds

val RespawnFeature = module("respawn") {
    require(get<AbyssFeatureConfig>().respawn.enabled) { "Respawn feature is disabled" }

    singleConfig<RespawnConfig>("respawn.yml")
    val listener = new(::RespawnListener)
    listeners(listener)

    launch {
        while (true) {
            delay(1.seconds)
            listener.tick()
        }
    }
}
