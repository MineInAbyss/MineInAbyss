package com.mineinabyss.features.tutorial

import com.mineinabyss.idofront.nms.aliases.toNMS
import net.minecraft.nbt.CompoundTag
import net.minecraft.server.level.ServerLevel
import net.minecraft.util.ProblemReporter
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntitySpawnRequest
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.decoration.BlockAttachedEntity
import net.minecraft.world.level.chunk.LevelChunkSection
import net.minecraft.world.level.storage.TagValueOutput
import net.minecraft.world.phys.Vec3
import org.bukkit.Chunk
import org.bukkit.World
import org.bukkit.craftbukkit.generator.CraftChunkData
import org.bukkit.generator.ChunkGenerator
import org.bukkit.generator.WorldInfo
import org.bukkit.util.BoundingBox
import java.util.*

class TutorialGenerator(world: World, bounds: BoundingBox) : ChunkGenerator() {
    private val xChunks = sectionsBetween(bounds.minX, bounds.maxX)
    private val zChunks = sectionsBetween(bounds.minZ, bounds.maxZ)
    private val spacing = xChunks.count() + MAX_VIEW_DISTANCE
    private val chunks = chunksOf(0).associate { (x, z) -> Chunk.getChunkKey(x, z) to templateOf(world.toNMS(), x, z, bounds) }

    fun copyAt(chunkX: Int) = (chunkX - xChunks.first).floorDiv(spacing)

    fun chunksOf(copy: Int) = xChunks.flatMap { x -> zChunks.map { z -> x + copy * spacing to z } }

    fun blockOffset(copy: Int) = copy * spacing * 16.0

    fun originalKey(chunkX: Int, chunkZ: Int) = Chunk.getChunkKey(chunkX - copyAt(chunkX) * spacing, chunkZ)

    // Called on worldgen threads
    override fun generateNoise(worldInfo: WorldInfo, random: Random, chunkX: Int, chunkZ: Int, chunkData: ChunkData) {
        val template = chunks[originalKey(chunkX, chunkZ)] ?: return
        val chunk = (chunkData as CraftChunkData).handle
        val offset = blockOffset(copyAt(chunkX)).toInt()

        template.sections.forEach { (y, section) ->
            // A copied section has no list of randomly ticking blocks until it is counted again
            chunk.sections[chunk.getSectionIndexFromSectionY(y)] = section.copy().apply { recalcBlockCounts() }
        }
        chunk.persistentDataContainer.putAll(template.persistentData.copy())
        template.blockEntities.forEach { tag ->
            chunk.setBlockEntityNbt(tag.copy().apply { putInt("x", getIntOr("x", 0) + offset) })
        }
    }

    fun spawnEntities(chunk: Chunk) {
        val offset = blockOffset(copyAt(chunk.x))
        val level = chunk.world.toNMS()

        chunks[originalKey(chunk.x, chunk.z)]?.entities?.forEach { tag ->
            EntityType.loadEntityRecursive(tag, level, EntitySpawnRequest(EntitySpawnReason.LOAD, false)) { entity ->
                // The centre of a wide painting can lie in the block next to the one it hangs from
                val position = (entity as? BlockAttachedEntity)?.pos?.let(Vec3::atLowerCornerOf) ?: entity.position()
                entity.setUUID(UUID.randomUUID())
                entity.setPos(position.add(offset, 0.0, 0.0))
                entity
            }?.let(level::addFreshEntityWithPassengers)
        }
    }

    // The max corner of region bounds is one past the last block
    private fun sectionsBetween(min: Double, max: Double) = (min.toInt() shr 4)..(max.toInt() - 1 shr 4)

    private fun templateOf(level: ServerLevel, x: Int, z: Int, bounds: BoundingBox): ChunkTemplate {
        val chunk = level.getChunk(x, z)
        val sections = sectionsBetween(bounds.minY, bounds.maxY)
            .associateWith { chunk.getSection(chunk.getSectionIndexFromSectionY(it)).copy() }
        val blockEntities = chunk.blockEntities.values
            .filter { it.blockPos.y shr 4 in sections }
            .map { it.saveWithFullMetadata(level.registryAccess()) }

        // Entities load after their chunk, getChunkEntities leaves out the ones still on disk
        level.`moonrise$getChunkTaskScheduler`().chunkHolderManager.getOrCreateEntityChunk(x, z, false)
        val entities = level.getChunkEntities(x, z)
            .filter { it.location.toVector() in bounds }
            .mapNotNull { entity ->
                val output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess())
                output.takeIf { entity.toNMS().save(it) }?.buildResult()
            }

        return ChunkTemplate(sections, blockEntities, chunk.persistentDataContainer.toTagCompound().copy(), entities)
    }

    private class ChunkTemplate(
        val sections: Map<Int, LevelChunkSection>,
        val blockEntities: List<CompoundTag>,
        val persistentData: CompoundTag,
        val entities: List<CompoundTag>,
    )

    private companion object {
        /** The farthest a client can ask to see, so copies never see each other */
        const val MAX_VIEW_DISTANCE = 32
    }
}
