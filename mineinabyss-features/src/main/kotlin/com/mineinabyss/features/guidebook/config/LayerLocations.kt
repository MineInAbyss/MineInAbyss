package com.mineinabyss.features.guidebook.config

import com.mineinabyss.idofront.serialization.VectorAltSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.Serializable
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.util.Vector

@Serializable
class LayerLocation(
    val id: String,
    val name: String,
    val layer: String,
    val position: @Serializable(VectorAltSerializer::class) Vector,
    @EncodeDefault(Mode.NEVER) val description: String = "",
    @EncodeDefault(Mode.NEVER) val image: String? = null,
)

@Serializable
class LayerLocationsConfig(
    val world: String = "world",
    val locations: List<LayerLocation> = emptyList(),
) {
    init {
        requireUniqueIds("location", locations.map { it.id })
    }

    operator fun get(id: String) = locations.firstOrNull { it.id == id }

    /** Resolved per call so a world that loads late still works */
    fun center(location: LayerLocation): Location? = Bukkit.getWorld(world)?.let(location.position::toLocation)
}
