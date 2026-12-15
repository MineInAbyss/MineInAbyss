package com.mineinabyss.features.helpers

import com.charleskorn.kaml.Yaml
import com.mineinabyss.dependencies.InjectedValue
import com.mineinabyss.dependencies.MutableDI
import com.mineinabyss.dependencies.get
import com.mineinabyss.idofront.features.singleConfig
import org.bukkit.plugin.Plugin
import kotlin.io.path.div
import kotlin.io.path.notExists

/** SingleConfig falls back to its default whenever decoding fails, which would hide typos behind a single log line */
inline fun <reified T : Any> MutableDI.generatedConfig(path: String, format: Yaml, default: T): InjectedValue<T> =
    singleConfig<T>(path) {
        this.format = format
        if ((get<Plugin>().dataPath / path).notExists()) this.default = default
    }
