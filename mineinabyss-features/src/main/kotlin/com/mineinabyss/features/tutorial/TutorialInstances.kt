package com.mineinabyss.features.tutorial

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.cartridge.region.Regions
import com.mineinabyss.features.abyss
import com.mineinabyss.idofront.nms.aliases.toNMS
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import kotlinx.serialization.Serializable
import org.bukkit.Bukkit
import org.bukkit.Chunk
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.WorldCreator
import org.bukkit.WorldType
import org.bukkit.entity.Player
import java.util.*
import java.util.concurrent.ConcurrentHashMap

@Serializable
data class TutorialInstancesConfig(
    /** Name of a Cartridge region in the main world */
    val region: String,
    val capacity: Int = 12,
    val spareCopies: Int = 2,
    val viewDistance: Int = 5,
)

class TutorialInstances(
    private val config: TutorialInstancesConfig,
    private val texts: Map<Long, List<TutorialEntity>>,
) {
    private val mainWorld = Bukkit.getWorlds().first()
    private val generator = TutorialGenerator(
        mainWorld,
        Regions.regions().region(mainWorld.name, config.region)?.bounds() ?: error("No Cartridge region ${config.region} with bounds in ${mainWorld.name}"),
    )
    private val copyByPlayer: MutableMap<UUID, Int> = ConcurrentHashMap()
    private var loadedCopies = emptySet<Int>()
    private val copiedTexts = Long2ObjectOpenHashMap<List<TutorialEntity>>()

    val tutorialWorld = createWorld()

    init {
        updateLoadedCopies()
    }

    /** Can be called from any thread */
    @Synchronized
    fun assign(playerId: UUID, original: Location): Location {
        val copy = copyByPlayer.getOrPut(playerId) {
            val counts = playerCounts()
            generateSequence(0, Int::inc).first { (counts[it] ?: 0) < config.capacity }
        }
        abyss.launch { updateLoadedCopies() }
        return toCopy(original, copy)
    }

    fun enter(player: Player, location: Location) {
        if (player.uniqueId in copyByPlayer) return

        player.teleportAsync(assign(player.uniqueId, location)).thenAccept { if (!it) leave(player.uniqueId) }
    }

    fun leave(playerId: UUID) {
        if (copyByPlayer.remove(playerId) != null) abyss.launch { updateLoadedCopies() }
    }

    private fun createWorld(): World {
        // MyWorlds loads every world it has seen before on startup, without our generator
        Bukkit.unloadWorld(WORLD_NAME, false)
        // The rest of the folder holds the id of the world, without it players who quit in a copy would rejoin in the main world
        val folder = mainWorld.worldPath.resolveSibling(WORLD_NAME).toFile()
        listOf("region", "entities", "poi").forEach { folder.resolve(it).deleteRecursively() }

        val world = WorldCreator(WORLD_NAME)
            .type(WorldType.FLAT)
            .generatorSettings("""{"layers":[],"biome":"minecraft:the_void"}""")
            .generateStructures(false)
            .generator(generator)
            .createWorld() ?: error("Could not create the tutorial world")
        world.viewDistance = config.viewDistance
        world.simulationDistance = config.viewDistance
        world.toNMS().gameRules.setAll(mainWorld.toNMS().gameRules, null)
        return world
    }

    private fun updateLoadedCopies() {
        val used = copyByPlayer.values.toSet()
        val wanted = used + generateSequence(0, Int::inc).filter { it !in used }.take(config.spareCopies)
        val added = wanted - loadedCopies
        val removed = loadedCopies - wanted
        loadedCopies = wanted

        removed.flatMap(generator::chunksOf).forEach { (x, z) -> tutorialWorld.removePluginChunkTicket(x, z, abyss) }
        added.forEach { copy ->
            generator.chunksOf(copy).forEach { (x, z) ->
                tutorialWorld.getChunkAtAsync(x, z).thenAccept { if (copy in loadedCopies) it.addPluginChunkTicket(abyss) }
            }
        }
    }

    fun playerCounts(): Map<Int, Int> = copyByPlayer.values.groupingBy { it }.eachCount()

    fun copyAt(location: Location) = generator.copyAt(location.blockX shr 4)

    fun toCopy(original: Location, copy: Int): Location =
        original.toLocation(tutorialWorld).add(generator.blockOffset(copy), 0.0, 0.0)

    fun toOriginal(location: Location): Location =
        location.toLocation(mainWorld).subtract(generator.blockOffset(copyAt(location)), 0.0, 0.0)

    fun textsIn(chunk: Chunk): List<TutorialEntity> = copiedTexts.getOrPut(chunk.chunkKey) {
        val copy = generator.copyAt(chunk.x)
        texts[generator.originalKey(chunk.x, chunk.z)].orEmpty().map { it.copy(location = toCopy(it.location, copy)) }
    }

    fun spawnEntities(chunk: Chunk) = generator.spawnEntities(chunk)

    fun close() {
        // Players online during a stop are saved after this and should come back to their copy
        if (Bukkit.isStopping()) return

        copyByPlayer.clear()
        // Dead players can not be teleported and would keep the world loaded
        tutorialWorld.players.filter { it.isDead }.forEach { it.spigot().respawn() }
        tutorialWorld.players.forEach {
            // Players with a passenger can not change worlds
            it.eject()
            // Not async, the world can only unload once everyone is out
            it.teleport(toOriginal(it.location))
        }
        check(Bukkit.unloadWorld(tutorialWorld, false)) { "Could not unload the tutorial world" }
    }

    private companion object {
        const val WORLD_NAME = "tutorial"
    }
}
