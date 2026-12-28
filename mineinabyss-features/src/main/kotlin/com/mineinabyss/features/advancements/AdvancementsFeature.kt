package com.mineinabyss.features.advancements

import com.charleskorn.kaml.PolymorphismStyle
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.mineinabyss.dependencies.addCloseable
import com.mineinabyss.dependencies.get
import com.mineinabyss.dependencies.module
import com.mineinabyss.dependencies.new
import com.mineinabyss.dependencies.single
import com.mineinabyss.dependencies.singleModule
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.features.advancements.map.AdvancementMapConfig
import com.mineinabyss.features.advancements.map.AdvancementMapMenu
import com.mineinabyss.features.goals.repository.GoalCache
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.features.goals.trackGoals
import com.mineinabyss.features.helpers.generatedConfig
import com.mineinabyss.features.overlay.OverlayFeature
import com.mineinabyss.features.overlay.Overlays
import com.mineinabyss.geary.papermc.ExternalItemLoading
import com.mineinabyss.geary.papermc.PrefabLoading
import com.mineinabyss.idofront.Idofront
import com.mineinabyss.idofront.commands.brigadier.Args
import com.mineinabyss.idofront.commands.brigadier.IdoCommand
import com.mineinabyss.idofront.commands.brigadier.oneOf
import com.mineinabyss.idofront.commands.brigadier.suggests
import com.mineinabyss.idofront.datastore.setupDataStore
import com.mineinabyss.idofront.features.DICommandContext
import com.mineinabyss.idofront.features.get
import com.mineinabyss.idofront.features.launch
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.mainCommand
import com.mineinabyss.idofront.features.plugin
import com.mineinabyss.idofront.messaging.info
import com.mineinabyss.idofront.messaging.success
import kotlinx.coroutines.future.await
import org.bukkit.plugin.java.JavaPlugin

val AdvancementsFeature = module("advancements") {
    require(get<AbyssFeatureConfig>().advancements.enabled) { "Advancements feature is disabled" }
    val yaml = Yaml(configuration = YamlConfiguration(strictMode = true, polymorphismStyle = PolymorphismStyle.Property))
    generatedConfig("advancements.yml", yaml, AdvancementsConfig())
    generatedConfig("advancementMap.yml", yaml, AdvancementMapConfig())

    single { GoalCache() }
    val repository by single { GoalRepository(get<AdvancementsConfig>().advancements.map { it.toGoal() }, get(), AdvancementStore) }
    val vanilla by single { new(::VanillaAdvancements) }
    val manager by single { new(::AdvancementManager) }
    single { new(::AdvancementMapMenu) }
    singleModule(OverlayFeature)
    val screenRedirect = AdvancementScreenRedirect(plugin as JavaPlugin, get())

    Idofront.setupDataStore(AdvancementStore)
    repository.isUnlocked = { player, goal -> manager.isUnlocked(player, goal.id) }
    repository.onComplete = manager::onComplete
    trackGoals(repository, get<AdvancementsConfig>().itemCategories, manager::onLoaded)
    listeners(vanilla, screenRedirect)
    screenRedirect.register()
    launch {
        // The icons are prefab items
        PrefabLoading.awaitLoaded().await()
        ExternalItemLoading.awaitLoaded().await()
        vanilla.register()
    }
    addCloseable {
        screenRedirect.unregister()
        Overlays.closeAll { it is AdvancementMapMenu.Screen }
    }
}.mainCommand {
    "advancement" {
        fun advancementArg() = Args.greedyString()
            .suggests { suggestFiltering(get<AdvancementsConfig>().advancements.map { it.id }) }
            .map { get<AdvancementsConfig>().byId(it) ?: fail("Unknown advancement $it") }

        "menu" {
            description = "Opens the advancement map"
            opensMap(unlockOnClick = false)
        }
        "unlockmenu" {
            description = "Opens the advancement map, click to unlock advancements and click again to revoke them"
            opensMap(unlockOnClick = true)
        }
        "unlock" {
            executes.asPlayer().args("advancement" to advancementArg()) { advancement ->
                get<AdvancementManager>().complete(player, advancement)
                sender.success("Unlocked advancement ${advancement.name}")
            }
        }
        "reset" {
            executes.asPlayer().args("advancement" to advancementArg()) { advancement ->
                get<AdvancementManager>().reset(player, advancement)
                sender.success("Reset progress for advancement ${advancement.name}")
            }
        }
        "status" {
            executes.asPlayer().args("advancement" to advancementArg()) { advancement ->
                val manager = get<AdvancementManager>()
                val state = when (manager.stateOf(player, advancement.id)) {
                    NodeState.LOCKED -> ", locked${advancement.requiresText}"
                    NodeState.IN_PROGRESS -> ""
                    NodeState.COMPLETED -> " (completed)"
                }
                sender.info("Progress for ${advancement.name}$state:")
                advancement.conditions.forEachIndexed { i, condition -> sender.info(" - ${condition.describe(manager.progressOf(player, advancement, i))}") }
            }
            executes.asPlayer {
                val manager = get<AdvancementManager>()
                get<AdvancementsConfig>().advancements.forEach { advancement ->
                    val state = when (manager.stateOf(player, advancement.id)) {
                        NodeState.LOCKED -> "locked${advancement.requiresText}"
                        NodeState.IN_PROGRESS -> "in progress"
                        NodeState.COMPLETED -> "completed"
                    }
                    sender.info(" - ${advancement.id}: $state")
                }
            }
        }
        "layer" {
            "reveal" {
                description = "Unlocks the first advancement of a layer on the map, and what it requires"
                executes.asPlayer().args("number" to Args.integer(min = 1)) { number ->
                    val page = get<AdvancementMapConfig>().pages.values.firstOrNull { it.cuts.isNotEmpty() } ?: fail("No page has cuts")
                    val layers = page.cuts.size + 1
                    if (number > layers) fail("There are only $layers layers")

                    val first = page.firstOf(number - 1) ?: fail("Nothing in layer $number can open it")
                    val manager = get<AdvancementManager>()
                    val ids = manager.withRequirements(first)
                    ids.mapNotNull(get<AdvancementsConfig>()::byId).forEach { manager.complete(player, it) }
                    sender.success("Revealed layer $number by unlocking $first and the ${ids.size - 1} it needs")
                }
            }
        }
    }
}

context(di: DICommandContext)
private fun IdoCommand.opensMap(unlockOnClick: Boolean) {
    executes.asPlayer { get<AdvancementMapMenu>().open(player, unlockOnClick = unlockOnClick) }
    executes.asPlayer().args("page" to Args.string().oneOf { get<AdvancementMapMenu>().pages.toList() }) { page ->
        get<AdvancementMapMenu>().open(player, page, unlockOnClick)
    }
}

private val Advancement.requiresText get() = if (requires.isEmpty()) "" else " (requires ${requires.joinToString()})"
