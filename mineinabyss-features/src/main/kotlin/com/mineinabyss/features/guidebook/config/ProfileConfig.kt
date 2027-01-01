package com.mineinabyss.features.guidebook.config

import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.Cost
import com.mineinabyss.idofront.commands.brigadier.IdoCommand.Companion.hasPermissionRecursive
import com.mineinabyss.idofront.serialization.StringsSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.Serializable
import me.clip.placeholderapi.PlaceholderAPI
import org.bukkit.entity.Player

@Serializable
class ProfileConfig(
    val title: String = "Profile",
    val purse: List<String> = emptyList(),
    val buttons: List<ProfileButton> = emptyList(),
    val backgrounds: Backgrounds = Backgrounds(),
    val stats: Stats = Stats(),
    val settings: Settings = Settings(),
    val help: Help = Help(),
    val commands: Commands = Commands(),
    val noRank: String = "Delver",
    val noGuild: String = "Not in a guild",
    val noDiscord: String = "Not linked",
    val noLayer: String = "None",
    val welcomeMessage: String = "",
    val messages: Messages = Messages(),
) {
    @Serializable
    class Messages(
        val cosmeticsUnavailable: String = "Cosmetics are not available",
        val guildsUnavailable: String = "Guilds are not available",
        val pvpDenied: String = "You cannot toggle PvP",
        val pvpLayerLocked: String = "PvP cannot be toggled in this layer",
        val keepInvDenied: String = "You cannot toggle keep inventory",
        val climbDenied: String = "You cannot toggle climbing",
        val unknownPlayer: String = "That player has never been here",
        val backgroundUnlocked: String = "New profile background: {name}",
        val backgroundBought: String = "You bought the background {name} for {cost}",
        val backgroundTooExpensive: String = "You need {cost} for this background",
    )

    @Serializable
    class Backgrounds(
        val title: String = "Background",
        val hint: String = "Change background",
        val inUse: String = "<green>In use",
        val use: String = "<gray>Click to use",
        val locked: String = "<red>Locked",
        val buy: String = "<gray>Click to buy for {cost}",
        val confirmBuy: String = "<yellow>Click again to buy for {cost}",
        val entries: List<ProfileBackground> = emptyList(),
    ) {
        init {
            requireUniqueIds("background", entries.map { it.id })
            require(entries.firstOrNull()?.isLocked != true) { "The first guidebook background is the default one and cannot be locked" }
        }
    }

    @Serializable
    class Stats(
        val hint: String = "Stats",
        val guild: StatSection = StatSection("Guild"),
        val record: StatSection = StatSection("Record"),
        val advancements: StatSection = StatSection("Advancements"),
    )

    @Serializable
    class Settings(val hint: String = "Settings", val sections: List<SettingSection> = emptyList(), val links: List<GuideButton> = emptyList())

    @Serializable
    class Help(val title: String = "Help", val hint: String = "Help", val links: List<GuideButton> = emptyList())

    @Serializable
    class Commands(val title: String = "Commands", val categories: List<CommandCategory> = emptyList()) {
        init {
            require(categories.distinctBy { it.id }.size == categories.size) { "Guidebook command categories need unique ids" }
        }
    }
}

/** @property framed Draws the emote inside a slot, for one without a frame of its own */
@Serializable
class ProfileButton(val emote: String, val hint: String, val actions: List<GuideAction> = emptyList(), val framed: Boolean = false)

/**
 * @property id Also the emote
 * @property locked Tells how to unlock it
 */
@Serializable
class ProfileBackground(
    val id: String,
    val name: String,
    @EncodeDefault(Mode.NEVER) val locked: String? = null,
    @EncodeDefault(Mode.NEVER) val cost: Cost? = null,
) {
    val isLocked get() = locked != null || cost != null
}

@Serializable
class StatSection(
    val title: String,
    val lines: @Serializable(StringsSerializer::class) List<String> = emptyList(),
    val rows: List<StatRow> = emptyList(),
)

@Serializable
class StatRow(val label: String, val value: String)

@Serializable
class SettingSection(val title: String, val rows: List<ProfileSetting> = emptyList())

@Serializable
class ProfileSetting(
    val label: String,
    @EncodeDefault(Mode.NEVER) val setting: GuideAction.Toggle.Setting? = null,
    @EncodeDefault(Mode.NEVER) val placeholder: String? = null,
    val onValues: @Serializable(StringsSerializer::class) List<String> = listOf("true", "yes", "on"),
    @EncodeDefault(Mode.NEVER) val permission: String? = null,
    val actions: List<GuideAction> = emptyList(),
) {
    val clickActions get() = actions.ifEmpty { listOfNotNull(setting?.let(GuideAction::Toggle)) }

    fun state(player: Player): Boolean? {
        if (setting != null) return setting.isOn(player)
        if (placeholder == null || !abyss.isPlaceholderApiLoaded) return null

        val value = PlaceholderAPI.setPlaceholders(player, placeholder)
        if (value == placeholder || value.isBlank()) return null
        return onValues.any { it.equals(value.trim(), ignoreCase = true) }
    }

    fun visibleTo(player: Player) = permission == null || player.hasPermissionRecursive(permission)
}

@Serializable
class CommandCategory(
    val id: String,
    val button: String,
    val title: String,
    val lines: @Serializable(StringsSerializer::class) List<String> = emptyList(),
)
