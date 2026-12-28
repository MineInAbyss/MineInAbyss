package com.mineinabyss.features.tutorial

import com.mineinabyss.dependencies.*
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.idofront.features.get
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.mainCommand
import com.mineinabyss.idofront.features.requirePlugins
import com.mineinabyss.idofront.features.singleConfig
import com.mineinabyss.idofront.messaging.info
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
            override val instances: TutorialInstances? = config.instances?.let { TutorialInstances(it, tutorialEntities) }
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
        context.instances?.close()
    }
}.mainCommand {
    "tutorial" {
        description = "Manages the copies of the tutorial"
        "enter" {
            executes.asPlayer { get<TutorialContext>().enter(player) }
        }
        "list" {
            executes {
                val counts = get<TutorialContext>().instances?.playerCounts() ?: fail("Tutorial instances are not configured")
                sender.info("${counts.values.sum()} players in ${counts.size} copies")
                counts.toSortedMap().forEach { (copy, players) -> sender.info("Copy $copy: $players") }
            }
        }
    }
}
