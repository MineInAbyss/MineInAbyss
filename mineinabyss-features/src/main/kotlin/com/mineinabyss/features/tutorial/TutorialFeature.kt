package com.mineinabyss.features.tutorial

import com.mineinabyss.dependencies.*
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.requirePlugins
import com.mineinabyss.idofront.features.singleConfig
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap
import it.unimi.dsi.fastutil.objects.ObjectArrayList
import org.bukkit.Chunk
import org.bukkit.Location

val TutorialFeature: DI.Module = module("tutorial") {
    require(get<AbyssFeatureConfig>().tutorial.enabled) { "Tutorial feature is disabled" }
    requirePlugins("DeeperWorld")

    val config by singleConfig<Tutorial>("tutorial.yml")
    val context = single<TutorialContext> {
        object : TutorialContext {
            override val firstJoinLocation: Location? = config.firstJoinLocation
            override val tutorialEntities: Long2ObjectOpenHashMap<ObjectArrayList<TutorialEntity>> =
                config.tutorialEntities.groupByTo(Long2ObjectOpenHashMap()) {
                    Chunk.getChunkKey(it.location)
                }.mapValuesTo(Long2ObjectOpenHashMap()) { (_, entities) ->
                    ObjectArrayList(entities)
                }

            override val entry: TutorialRegion = config.start
            override val exit: TutorialRegion = config.end
        }
    }.value

    listeners(new(::TutorialListener))
    // Players already online were sent their chunks before the listener existed
    context.tutorialEntities.values.flatten().forEach { entity ->
        val chunkKey = Chunk.getChunkKey(entity.location)
        entity.location.world.players.filter { it.isChunkSent(chunkKey) }.forEach(entity::send)
    }
    addCloseable {
        context.tutorialEntities.values.flatten().groupBy({ it.location.world }, { it.id }).forEach { (world, ids) ->
            world.players.forEach { ClientEntities.remove(it, ids) }
        }
    }
}
