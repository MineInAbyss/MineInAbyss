package com.mineinabyss.features.advancements.menu.page

import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.mineinabyss.features.abyss
import kotlinx.serialization.DeserializationStrategy
import java.nio.file.Path
import kotlin.io.path.div
import kotlin.io.path.exists
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.readText

class PageFiles(folder: Path) {
    private val layoutFile = CachedFile(folder / "layout.yml", MenuLayout.serializer(), MenuLayout())
    private val glyphsFile = CachedFile(folder / "glyphs.yml", Glyphs.serializer(), Glyphs())

    val layout get() = layoutFile.read()
    val glyphs get() = glyphsFile.read()

    private class CachedFile<T>(private val path: Path, private val serializer: DeserializationStrategy<T>, private val empty: T) {
        private var stamp: Any? = null
        private var value = empty

        fun read(): T {
            if (!path.exists()) return empty
            val now = path.getLastModifiedTime()
            if (now != stamp) {
                stamp = now
                value = runCatching { YAML.decodeFromString(serializer, path.readText()) }
                    .onFailure { abyss.logger.w("Couldn't read $path: ${it.message}") }
                    .getOrDefault(value)
            }
            return value
        }
    }

    private companion object {
        val YAML = Yaml(configuration = YamlConfiguration(strictMode = false))
    }
}
