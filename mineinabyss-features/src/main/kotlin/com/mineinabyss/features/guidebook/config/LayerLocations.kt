package com.mineinabyss.features.guidebook.config

import com.mineinabyss.features.abyss
import com.mineinabyss.idofront.serialization.VectorAltSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.Serializable
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.util.Vector
import kotlin.io.path.div
import kotlin.io.path.notExists

@Serializable
class LayerLocation(
    val id: String,
    val name: String,
    val layer: String,
    @EncodeDefault(Mode.NEVER) val region: String? = null,
    @EncodeDefault(Mode.NEVER) val position: @Serializable(VectorAltSerializer::class) Vector? = null,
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
}

class LayerLocationRegistry(private val config: LayerLocationsConfig) {
    val locations: List<LayerLocation> get() = config.locations

    private val byId = config.locations.associateBy { it.id }

    private val regionCenters: Map<String, Vector> = runCatching { readRegionCenters() }
        .onFailure { abyss.logger.w("Could not read WorldGuard regions for ${config.world}: $it") }
        .getOrDefault(emptyMap())

    operator fun get(id: String) = byId[id]

    /** Resolved per call so a world that loads late still works */
    fun center(location: LayerLocation): Location? {
        val position = location.position ?: location.region?.let(regionCenters::get) ?: return null
        return Bukkit.getWorld(config.world)?.let(position::toLocation)
    }

    /** Read directly to avoid a WorldGuard dependency */
    private fun readRegionCenters(): Map<String, Vector> {
        val file = abyss.dataPath.parent / "WorldGuard/worlds/${config.world}/regions.yml"
        if (file.notExists()) return emptyMap()
        val regions = YamlConfiguration.loadConfiguration(file.toFile()).getConfigurationSection("regions") ?: return emptyMap()
        return regions.getKeys(false)
            .mapNotNull { id -> regions.getConfigurationSection(id)?.regionCenter()?.let { id to it } }
            .toMap()
    }

    private fun ConfigurationSection.regionCenter(): Vector? {
        val min = getConfigurationSection("min")
        val max = getConfigurationSection("max")
        if (min != null && max != null) return min.vector().getMidpoint(max.vector())
        val points = getMapList("points")
        val xs = points.mapNotNull { (it["x"] as? Number)?.toDouble() }
        val zs = points.mapNotNull { (it["z"] as? Number)?.toDouble() }
        if (xs.isEmpty() || zs.isEmpty()) return null
        return Vector(xs.average(), (getDouble("min-y") + getDouble("max-y")) / 2, zs.average())
    }

    private fun ConfigurationSection.vector() = Vector(getDouble("x"), getDouble("y"), getDouble("z"))
}
