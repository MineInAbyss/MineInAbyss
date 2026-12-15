package com.mineinabyss.features.guidebook.config

import com.hibiscusmc.hmccosmetics.gui.Menus
import com.mineinabyss.components.editPlayerData
import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.dependencies.DI
import com.mineinabyss.dependencies.scope
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.overlay.PageContext
import com.mineinabyss.features.guilds.GuildFeature
import com.mineinabyss.features.guilds.menus.GuildMainMenu
import com.mineinabyss.features.helpers.cosmeticUser
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.keepinventory.KeepInvFeature
import com.mineinabyss.features.pvp.PvpFeature
import com.mineinabyss.geary.autoscan.ExcludeAutoScan
import com.mineinabyss.guiy.canvas.guiy
import com.mineinabyss.idofront.commands.brigadier.IdoCommand.Companion.hasPermissionRecursive
import com.mineinabyss.idofront.messaging.error
import com.mineinabyss.idofront.plugin.Plugins
import com.mineinabyss.idofront.serialization.KeySerializer
import com.mineinabyss.idofront.textcomponents.miniMsg
import com.mineinabyss.staminaclimb.climbEnabled
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import org.bukkit.Bukkit
import org.bukkit.entity.Player

/** Serial names are verbs like run_command rather than command because Geary's autoscan registers every serializable class globally */
@Serializable
sealed interface GuideAction {
    fun run(ctx: PageContext)

    /** The play_sound achievement reward uses the same serial name */
    @ExcludeAutoScan
    @Serializable @SerialName("play_sound")
    class PlaySound(val sound: @Serializable(KeySerializer::class) Key, val volume: Float = 1f, val pitch: Float = 1f) : GuideAction {
        override fun run(ctx: PageContext) = ctx.player.playSound(Sound.sound(sound, Sound.Source.MASTER, volume, pitch))
    }

    /** @property closeBook Needed by commands that open an inventory */
    @Serializable @SerialName("run_command")
    class Command(val command: String, val closeBook: Boolean = true) : GuideAction {
        override fun run(ctx: PageContext) {
            val line = ctx.withName(command)
            if (closeBook) ctx.runOutside { ctx.player.performCommand(line) } else ctx.player.performCommand(line)
        }
    }

    @Serializable @SerialName("console_command")
    class Console(val command: String) : GuideAction {
        override fun run(ctx: PageContext) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), ctx.withName(command))
        }
    }

    @Serializable @SerialName("send_message")
    class Message(val message: String) : GuideAction {
        override fun run(ctx: PageContext) = ctx.player.sendMessage(ctx.withName(message).miniMsg())
    }

    @Serializable @SerialName("open_page")
    class Open(val page: String) : GuideAction {
        override fun run(ctx: PageContext) = ctx.openById(page)
    }

    @Serializable @SerialName("go_back")
    object Back : GuideAction {
        override fun run(ctx: PageContext) = ctx.back()
    }

    @Serializable @SerialName("close_book")
    object Close : GuideAction {
        override fun run(ctx: PageContext) = ctx.close()
    }

    @Serializable @SerialName("open_menu")
    class Menu(val menu: Type) : GuideAction {
        @Serializable
        enum class Type {
            @SerialName("cosmetics") COSMETICS,
            @SerialName("guild") GUILD,
        }

        override fun run(ctx: PageContext) {
            val player = ctx.player
            val messages = ctx.guide.profile.messages
            when (menu) {
                Type.COSMETICS -> {
                    if (!abyss.isHMCCosmeticsEnabled) return player.error(messages.cosmeticsUnavailable)
                    ctx.runOutside { Menus.getDefaultMenu()?.openMenu(player.cosmeticUser) }
                }
                Type.GUILD -> {
                    if (!isLoaded(GuildFeature)) return player.error(messages.guildsUnavailable)
                    ctx.runOutside { guiy(player) { GuildMainMenu(player, openedFromHQ = true) } }
                }
            }
        }
    }

    @Serializable @SerialName("toggle_setting")
    class Toggle(val setting: Setting) : GuideAction {
        @Serializable
        enum class Setting {
            @SerialName("pvp") PVP,
            @SerialName("keepinv") KEEP_INV,
            @SerialName("climb") CLIMB,
            @SerialName("welcome") WELCOME;

            fun isOn(player: Player) = when (this) {
                PVP -> player.playerDataOrNull?.pvpStatus == true
                KEEP_INV -> player.playerDataOrNull?.keepInvStatus != false
                CLIMB -> isClimbLoaded() && player.climbEnabled
                WELCOME -> player.playerDataOrNull?.showWelcomeMessage != false
            }
        }

        override fun run(ctx: PageContext) {
            val player = ctx.player
            val messages = ctx.guide.profile.messages
            when (setting) {
                Setting.PVP -> {
                    if (!isLoaded(PvpFeature) || !player.hasPermissionRecursive("mineinabyss.pvp"))
                        return player.error(messages.pvpDenied)
                    if (player.location.layer?.hasPvpDefault == true) return player.error(messages.pvpLayerLocked)
                    player.editPlayerData {
                        pvpStatus = !pvpStatus
                        pvpUndecided = false
                    }
                }
                Setting.KEEP_INV -> {
                    if (!isLoaded(KeepInvFeature) || !player.hasPermissionRecursive("mineinabyss.keepinv"))
                        return player.error(messages.keepInvDenied)
                    player.editPlayerData { keepInvStatus = !keepInvStatus }
                }
                // The command also swaps the climbable block tags that StaminaClimb keeps internal
                Setting.CLIMB -> {
                    if (!isClimbLoaded() || !player.hasPermissionRecursive("staminaclimb.climb"))
                        return player.error(messages.climbDenied)
                    player.performCommand("climb")
                }
                Setting.WELCOME -> player.editPlayerData { showWelcomeMessage = !showWelcomeMessage }
            }
            ctx.refresh()
        }
    }
}

private fun isLoaded(feature: DI.Module) = abyss.scope.getOrNull(feature) != null

private fun isClimbLoaded() = Plugins.isEnabled("StaminaClimb")

internal fun PageContext.withName(text: String) = text.replace("{player}", player.name)

/** @property hint Shown while aimed at instead of the label, for labels that are only an emote */
@Serializable
class GuideButton(
    val label: String,
    val actions: List<GuideAction> = emptyList(),
    @EncodeDefault(Mode.NEVER) val hint: String? = null,
)
