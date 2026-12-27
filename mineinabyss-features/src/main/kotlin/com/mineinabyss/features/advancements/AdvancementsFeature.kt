package com.mineinabyss.features.advancements

import com.charleskorn.kaml.PolymorphismStyle
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.mineinabyss.dependencies.addCloseable
import com.mineinabyss.dependencies.get
import com.mineinabyss.dependencies.module
import com.mineinabyss.dependencies.new
import com.mineinabyss.dependencies.single
import com.mineinabyss.features.AbyssFeatureConfig
import com.mineinabyss.features.advancements.menu.AdvancementMenuListener
import com.mineinabyss.features.advancements.menu.MenusHolder
import com.mineinabyss.features.advancements.menu.rig.openBlockedReason
import com.mineinabyss.features.goals.ConditionProgress
import com.mineinabyss.features.goals.goalListener.ClimbFactListener
import com.mineinabyss.features.goals.goalListener.GoalListener
import com.mineinabyss.features.goals.repository.GoalCache
import com.mineinabyss.features.goals.repository.GoalRepository
import com.mineinabyss.idofront.Idofront
import com.mineinabyss.idofront.commands.brigadier.Args
import com.mineinabyss.idofront.commands.brigadier.suggests
import com.mineinabyss.idofront.datastore.setupDataStore
import com.mineinabyss.idofront.features.get
import com.mineinabyss.idofront.features.listeners
import com.mineinabyss.idofront.features.mainCommand
import com.mineinabyss.idofront.features.singleConfig
import com.mineinabyss.idofront.messaging.info
import com.mineinabyss.idofront.messaging.success
import org.bukkit.Bukkit

val AdvancementsFeature = module("advancements") {
    require(get<AbyssFeatureConfig>().advancements.enabled) { "Advancements feature is disabled" }
    singleConfig<AdvancementsConfig>("advancements.yml") {
        default = AdvancementsConfig()
        format = Yaml(configuration = YamlConfiguration(strictMode = false, polymorphismStyle = PolymorphismStyle.Property))
    }
    single { GoalCache() }
    single { GoalRepository(get<AdvancementsConfig>().advancements.map { it.toGoal() }, get(), AdvancementStore) }
    single {
        AdvancementManager(get(), get()).also { manager ->
            manager.repository.onComplete = manager::onComplete
        }
    }
    Idofront.setupDataStore(AdvancementStore)
    single { MenusHolder(get(), get(), get()) }
    val manager = get<AdvancementManager>()
    listeners(GoalListener(manager.repository, get<AdvancementsConfig>().itemCategories, manager::autoStart), new(::AdvancementMenuListener))
    addCloseable { get<MenusHolder>().closeAll() }
    if (Bukkit.getPluginManager().isPluginEnabled("StaminaClimb")) {
        listeners(new(::ClimbFactListener))
    }
}.mainCommand {
    "advancement" {
        for ((name, unlockOnClick) in listOf("menu" to false, "unlockmenu" to true)) name {
            description = if (unlockOnClick) "Opens the advancement menu, click to unlock advancements and right click to revoke them"
            else "Opens the advancement menu"
            val pageArg = Args.string().suggests { suggestFiltering(get<MenusHolder>().names.toList()) }
            executes.asPlayer().args("page" to pageArg) { page ->
                val menus = get<MenusHolder>()
                menus.tryRemovePlayer(player)
                if (page !in menus.names) fail("Unknown advancement page $page")
                openBlockedReason(player)?.let { fail(it) }
                menus.addMenu(player, page, unlockOnClick)
            }
        }
        val advancementIdArg = { Args.greedyString().suggests { suggestFiltering(get<AdvancementsConfig>().advancements.map { it.id }) } }

        "unlock" {
            executes.asPlayer().args("advancement" to advancementIdArg()) { id ->
                val advancement = get<AdvancementsConfig>().byId(id) ?: fail("Unknown advancement $id")
                get<AdvancementManager>().repository.forceComplete(player, advancement.toGoal())
                sender.success("Unlocked advancement ${advancement.name}")
            }
        }
        "reset" {
            executes.asPlayer().args("advancement" to advancementIdArg()) { id ->
                val advancement = get<AdvancementsConfig>().byId(id) ?: fail("Unknown advancement $id")
                val manager = get<AdvancementManager>()
                manager.repository.resetGoal(player, advancement.toGoal())
                manager.onReset(player, advancement.toGoal())
                sender.success("Reset progress for advancement ${advancement.name}")
            }
        }
        "status" {
            executes.asPlayer().args("advancement" to advancementIdArg()) { id ->
                val advancement = get<AdvancementsConfig>().byId(id) ?: fail("Unknown advancement $id")
                val progress = get<AdvancementManager>().repository.progress(player, advancement.id) ?: fail("Advancement ${advancement.name} not started${if (advancement.requires.isEmpty()) "" else " (requires ${advancement.requires.joinToString()})"}")
                val state = if (progress.completed) " (completed)" else ""
                sender.info("Progress for ${advancement.name}$state:")
                advancement.conditions.forEachIndexed { i, condition ->
                    sender.info(" - ${condition.describe(progress.conditions[i] ?: ConditionProgress())}")
                }
            }
            executes.asPlayer {
                val repository = get<AdvancementManager>().repository
                val all = repository.allProgress(player)
                get<AdvancementsConfig>().advancements.forEach { advancement ->
                    val progress = all[advancement.id]
                    val state = when {
                        progress == null -> "locked${if (advancement.requires.isEmpty()) "" else " (requires ${advancement.requires.joinToString()})"}"
                        progress.completed -> "completed"
                        else -> "in progress"
                    }
                    sender.info(" - ${advancement.id}: $state")
                }
            }
        }
        "layer" {
            "reveal" {
                description = "Unlocks the first advancement of a layer on the map, and what it requires"
                executes.asPlayer().args("number" to Args.integer(min = 1)) { number ->
                    val menus = get<MenusHolder>()
                    if (menus.layerCount == 0) fail("No page has cuts")
                    if (number > menus.layerCount) fail("There are only ${menus.layerCount} layers")
                    val ids = menus.unlocksForLayer(number) ?: fail("Nothing in layer $number can open it")
                    val repository = get<AdvancementManager>().repository
                    ids.mapNotNull(get<AdvancementsConfig>()::byId).forEach { repository.forceComplete(player, it.toGoal()) }
                    sender.success("Revealed layer $number by unlocking ${ids.last()} and the ${ids.size - 1} it needs")
                }
            }
        }
    }
}
