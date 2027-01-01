package com.mineinabyss.features.guidebook

import com.charleskorn.kaml.PolymorphismStyle
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.dependencies.*
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.*
import com.mineinabyss.features.guidebook.overlay.*
import com.mineinabyss.features.helpers.editMobRecord
import com.mineinabyss.features.helpers.forgetMobs
import com.mineinabyss.features.helpers.forgetRevealed
import com.mineinabyss.features.helpers.forgetVisits
import com.mineinabyss.features.helpers.generatedConfig
import com.mineinabyss.features.helpers.markVisited
import com.mineinabyss.features.helpers.mobRecords
import com.mineinabyss.features.helpers.revealedLayers
import com.mineinabyss.features.helpers.visitedLayers
import com.mineinabyss.features.layers.LayersFeature
import com.mineinabyss.features.overlay.OverlayFeature
import com.mineinabyss.geary.papermc.gearyWorld
import com.mineinabyss.idofront.commands.brigadier.Args
import com.mineinabyss.idofront.commands.brigadier.context.IdoPlayerCommandContext
import com.mineinabyss.idofront.commands.brigadier.map
import com.mineinabyss.idofront.commands.brigadier.oneOf
import com.mineinabyss.idofront.features.*
import com.mineinabyss.idofront.messaging.info
import com.mineinabyss.idofront.messaging.success

private const val ADMIN_PERMISSION = "mineinabyss.guidebook.admin"

val GuideBookFeature = module("guidebook") {
    require(get<AbyssFeatureConfig>().guidebook.enabled) { "Guidebook feature is disabled" }
    singleModule(LayersFeature)

    val yaml = Yaml(configuration = YamlConfiguration(strictMode = true, polymorphismStyle = PolymorphismStyle.Property))
    generatedConfig("guidebook/style.yml", yaml, GuideStyle())
    generatedConfig("guidebook/profile.yml", yaml, ProfileConfig())
    generatedConfig("guidebook/layers.yml", yaml, LayersGuideConfig())
    generatedConfig("guidebook/bestiary.yml", yaml, BestiaryConfig())
    generatedConfig("guidebook/gameplay.yml", yaml, GameplayConfig())
    generatedConfig("guidebook/locations.yml", yaml, LayerLocationsConfig())
    single { new(::GuideContent) }
    single { new(::GuideImages) }
    if (new(::GuidePack).publish()) abyss.logger.i("The guidebook pack changed, players get it the next time Packy sends their pack")
    single { new(::OverlayPages) }
    single { new(::OverlayBook) }
    singleModule(OverlayFeature)
    listeners(new(::GuideBookListener))
    val sightings = new(::MobSightings)
    listeners(sightings)
    gearyWorld { createOpenGuideBookAction(get()) }
    addCloseable {
        sightings.stop()
        get<OverlayBook>().closeAll()
    }
}.mainCommand {
    "profile" {
        description = "Opens a player's profile"
        executes.asPlayer {
            get<OverlayBook>().open(player)
        }
        executes.asPlayer().args("player" to Args.offlinePlayer()) { owner ->
            val book = get<OverlayBook>()
            abyss.launch { book.openProfile(player, owner) }
        }
    }
    "guidebook" {
        description = "Opens the guidebook"
        executes.asPlayer {
            get<OverlayBook>().open(player)
        }
        "admin" {
            "background" {
                val backgroundArg = Args.string()
                    .oneOf { get<GuideContent>().profile.backgrounds.entries.map { it.id } }
                    .map { id -> get<GuideContent>().background(id)!! }
                "unlock" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer().args("background" to backgroundArg) { background ->
                        player.unlock(background)
                        sender.success("Unlocked ${background.name} for ${player.name}")
                    }
                }
                "lock" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer().args("background" to backgroundArg) { background ->
                        player.lock(background)
                        sender.success("Locked ${background.name} for ${player.name}")
                    }
                }
            }
            "bestiary" {
                val mobArg = Args.string().oneOf { get<GuideContent>().bestiary.mobs.map { it.id } }
                "see" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer().args("mob" to mobArg) { mob ->
                        player.editMobRecord(mob) { copy(seen = seen + 1) }
                        sender.success("Counted $mob as seen once more")
                    }
                }
                "kill" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer().args("mob" to mobArg) { mob ->
                        player.editMobRecord(mob) { copy(seen = maxOf(seen, 1), kills = kills + 1) }
                        sender.success("Counted $mob as killed once more")
                    }
                }
                "complete" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer {
                        get<GuideContent>().bestiary.mobs.forEach { player.editMobRecord(it.id) { copy(seen = maxOf(seen, 1000), kills = maxOf(kills, 1000)) } }
                        sender.success("Every creature is known now")
                    }
                }
                "forget" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer {
                        player.forgetMobs()
                        sender.success("Forgot every creature")
                    }
                }
                "status" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer {
                        val records = player.mobRecords.map { (id, record) -> "$id: seen ${record.seen}, killed ${record.kills}" }
                        sender.info(records.joinToString("\n").ifEmpty { "No creature seen yet" })
                    }
                }
            }
            "map" {
                fun IdoPlayerCommandContext.resetting(reset: () -> Unit) {
                    get<OverlayBook>().close(player)
                    reset()
                }
                "replay" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer {
                        resetting { player.forgetRevealed() }
                        sender.success("Every uncovered layer plays its reveal again")
                    }
                }
                "fog" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer {
                        resetting { player.forgetVisits() }
                        sender.success("Forgot every visited layer, the map is fogged until you enter them again")
                    }
                }
                "visit" {
                    // The client sorts suggestions alphabetically
                    val layerArg = Args.string()
                        .oneOf { get<GuideContent>().layers.layers.mapIndexed { i, layer -> "$i-${layer.id}" } }
                        .map { it.substringAfter('-') }
                    executes.withPermission(ADMIN_PERMISSION).asPlayer().args("layer" to layerArg) { id ->
                        resetting { player.markVisited(id) }
                        sender.success("Marked $id as visited")
                    }
                }
                "status" {
                    executes.withPermission(ADMIN_PERMISSION).asPlayer {
                        val content = get<GuideContent>()
                        sender.info("Visited: ${content.inDepthOrder(player.visitedLayers)}")
                        sender.info("Revealed: ${content.inDepthOrder(player.revealedLayers)}")
                        sender.info("Uncovered: ${content.inDepthOrder(content.discovered(player))}")
                    }
                }
            }
        }
    }
}
