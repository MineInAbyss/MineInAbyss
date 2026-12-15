package com.mineinabyss.features.guidebook.config

import com.mineinabyss.features.abyss
import com.mineinabyss.idofront.commands.brigadier.IdoCommand.Companion.hasPermissionRecursive
import com.mineinabyss.idofront.serialization.StringsSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import me.clip.placeholderapi.PlaceholderAPI
import org.bukkit.entity.Player

@Serializable
class ProfileConfig(
    val title: String = "Profile",
    val identity: Identity = Identity(),
    val appearance: Appearance = Appearance(),
    val settings: Settings = Settings(),
    val commands: Commands = Commands(),
    val figureHint: String = "Click and move to turn, scroll to spin",
    val figureGrabbedHint: String = "Click to let go",
    val noRank: String = "Delver",
    val patreon: String = ":patreon: <#f96854>Patreon",
    val noWhistle: String = "none",
    val guildInfo: String = "(lvl {level}, {members} members)",
    val noGuild: String = "None",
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
    )

    @Serializable
    class Identity(val header: String = "{name}", val blocks: List<ProfileBlock> = emptyList(), val buttons: List<GuideButton> = emptyList())

    @Serializable
    class Appearance(val title: String = "Appearance", val buttons: List<GuideButton> = emptyList())

    @Serializable
    class Settings(val title: String = "Settings", val rows: List<ProfileSetting> = emptyList(), val links: List<GuideButton> = emptyList())

    @Serializable
    class Commands(val title: String = "Commands", val categories: List<CommandCategory> = emptyList()) {
        init {
            require(categories.distinctBy { it.id }.size == categories.size) { "Guidebook command categories need unique ids" }
        }
    }
}

/** @property align Left keeps the lines left aligned to each other, centred as a group */
@Serializable
class ProfileBlock(val lines: @Serializable(StringsSerializer::class) List<String>, val align: Align = Align.CENTER) {
    @Serializable
    enum class Align {
        @SerialName("center") CENTER,
        @SerialName("left") LEFT,
    }
}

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
