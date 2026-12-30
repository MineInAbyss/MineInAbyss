package com.mineinabyss.features.guidebook.config

import com.hibiscusmc.hmccosmetics.gui.Menus
import com.mineinabyss.components.editPlayerData
import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.dependencies.DI
import com.mineinabyss.dependencies.scope
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.editProfile
import com.mineinabyss.features.guidebook.overlay.OverlayBook.Screen
import com.mineinabyss.features.guidebook.profile
import com.mineinabyss.features.guilds.GuildFeature
import com.mineinabyss.features.guilds.menus.GuildMainMenu
import com.mineinabyss.features.helpers.cosmeticUser
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.keepinventory.KeepInvFeature
import com.mineinabyss.features.pvp.PvpFeature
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
import org.bukkit.entity.Player

/** Serial names are verbs like run_command rather than command because Geary's autoscan registers every serializable class globally */
@Serializable
sealed interface GuideAction {
    fun run(ctx: Screen)

    @Serializable @SerialName("play_sound")
    class PlaySound(val sound: @Serializable(KeySerializer::class) Key, val volume: Float = 1f, val pitch: Float = 1f) : GuideAction {
        override fun run(ctx: Screen) = ctx.player.playSound(Sound.sound(sound, Sound.Source.MASTER, volume, pitch))
    }

    /** @property closeBook Needed by commands that open an inventory */
    @Serializable @SerialName("run_command")
    class Command(val command: String, val closeBook: Boolean = true) : GuideAction {
        override fun run(ctx: Screen) {
            val line = ctx.withName(command)
            if (closeBook) ctx.runOutside { ctx.player.performCommand(line) } else ctx.player.performCommand(line)
        }
    }

    @Serializable @SerialName("send_message")
    class Message(val message: String) : GuideAction {
        override fun run(ctx: Screen) = ctx.player.sendMessage(ctx.withName(message).miniMsg())
    }

    @Serializable @SerialName("open_menu")
    class Menu(val menu: Type) : GuideAction {
        @Serializable
        enum class Type {
            @SerialName("cosmetics") COSMETICS,
            @SerialName("guild") GUILD,
        }

        override fun run(ctx: Screen) {
            val player = ctx.player
            val messages = ctx.messages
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
            @SerialName("welcome") WELCOME,
            @SerialName("show_armor") SHOW_ARMOR,
            @SerialName("show_coins") SHOW_COINS,
            @SerialName("show_discord") SHOW_DISCORD;

            fun isOn(player: Player) = when (this) {
                PVP -> player.playerDataOrNull?.pvpStatus == true
                KEEP_INV -> player.playerDataOrNull?.keepInvStatus != false
                CLIMB -> isClimbLoaded() && player.climbEnabled
                WELCOME -> player.playerDataOrNull?.showWelcomeMessage != false
                SHOW_ARMOR -> player.profile.showArmor
                SHOW_COINS -> player.profile.showCoins
                SHOW_DISCORD -> player.profile.showDiscord
            }
        }

        override fun run(ctx: Screen) {
            val player = ctx.player
            val messages = ctx.messages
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
                Setting.SHOW_ARMOR -> player.editProfile { copy(displayProfileArmor = !displayProfileArmor) }
                Setting.SHOW_COINS -> player.editProfile { copy(showCoins = !showCoins) }
                Setting.SHOW_DISCORD -> player.editProfile { copy(showDiscord = !showDiscord) }
            }
            ctx.refresh()
        }
    }
}

private fun isLoaded(feature: DI.Module) = abyss.scope.getOrNull(feature) != null

private fun isClimbLoaded() = Plugins.isEnabled("StaminaClimb")

@Serializable
class GuideButton(
    val label: String,
    val actions: List<GuideAction> = emptyList(),
    @EncodeDefault(Mode.NEVER) val hint: String? = null,
)
