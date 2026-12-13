package com.mineinabyss.features.locks.menus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guilds.extensions.getGuildMembers
import com.mineinabyss.features.guilds.extensions.getGuildName
import com.mineinabyss.features.helpers.TitleItem
import com.mineinabyss.features.helpers.playerName
import com.mineinabyss.features.locks.LockMessages
import com.mineinabyss.features.locks.error
import com.mineinabyss.features.locks.lockText
import com.mineinabyss.guiy.canvas.LocalGuiyOwner
import com.mineinabyss.guiy.components.Item
import com.mineinabyss.guiy.components.canvases.Chest
import com.mineinabyss.guiy.components.lists.ScrollDirection
import com.mineinabyss.guiy.components.lists.VerticalScrollbarTrack
import com.mineinabyss.guiy.components.lists.VerticalScrollingGrid
import com.mineinabyss.guiy.components.lists.rememberScrollableState
import com.mineinabyss.guiy.modifiers.click.clickable
import com.mineinabyss.guiy.navigation.LocalBackGestureDispatcher
import com.mineinabyss.idofront.time.ticks
import io.papermc.paper.dialog.Dialog
import io.papermc.paper.registry.data.dialog.ActionButton
import io.papermc.paper.registry.data.dialog.DialogBase
import io.papermc.paper.registry.data.dialog.action.DialogAction
import io.papermc.paper.registry.data.dialog.action.DialogActionCallback
import io.papermc.paper.registry.data.dialog.input.DialogInput
import io.papermc.paper.registry.data.dialog.type.DialogType
import kotlinx.coroutines.delay
import me.dvyy.compose.mini.layout.modifiers.height
import me.dvyy.compose.mini.modifier.Modifier
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import org.bukkit.Bukkit
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player

private const val NAME_INPUT = "lock_player_name"
private const val DIALOG_DELAY_TICKS = 2
private const val SCROLLBAR_ROWS = MENU_ROWS - 2
private const val BACKGROUND = ":space_-8::geary_grid_menu:"

/** @param reopen opens the calling menu again after the by-name dialog, which needs the menu closed while it is shown */
@Composable
internal fun AddPlayerMenu(messages: LockMessages, player: Player, target: EntryTarget, reopen: () -> Unit) {
    Chest(BACKGROUND, Modifier.height(MENU_ROWS.dp)) {
        val owner = LocalGuiyOwner.current
        val back = LocalBackGestureDispatcher.current
        val candidates = remember {
            // In bulk, players on only some of the locks can still be added to the rest
            val existing = target.entries.filter { it.presentIn >= target.total }.mapTo(mutableSetOf()) { it.id }
            val guildMembers = player.getGuildName()?.getGuildMembers().orEmpty().map { it.player }
            (Bukkit.getOnlinePlayers().filter(player::canSee) + guildMembers)
                .distinctBy { it.uniqueId }
                .filter { it.uniqueId != player.uniqueId && it.uniqueId !in target.excluded && it.uniqueId !in existing }
                .sortedWith(compareBy<OfflinePlayer> { !it.isOnline }.thenBy { it.name?.lowercase() })
        }

        val scrollState = rememberScrollableState(ScrollDirection.VERTICAL)
        VerticalScrollingGrid(candidates, GRID_COLUMNS, MENU_ROWS, state = scrollState) { candidate ->
            Item(
                playerItem(
                    candidate.uniqueId,
                    lockText("<gold><player>", unparsed("player", playerName(candidate.uniqueId))),
                    lockText(if (candidate.isOnline) "<green>Online" else "<gray>Guild member"),
                    lockText("<yellow>Click <gray>to give access"),
                ),
                Modifier.clickable {
                    whoClicked.playSound(LockMenuSounds.ADD_PLAYER)
                    target.add(candidate.uniqueId)
                    back.onBack()
                }
            )
        }
        VerticalScrollbarTrack(scrollState, SCROLLBAR_ROWS, TitleItem.scrollbarModel, at(GRID_COLUMNS, 1))

        SlotButton(TitleItem.of("<red><b>Back"), GRID_COLUMNS, MENU_ROWS - 1) {
            whoClicked.playSound(LockMenuSounds.PAGE)
            back.onBack()
        }
        SlotButton(TitleItem.of("<green><b>Add by name", "<gray>For players that are offline"), GRID_COLUMNS, 0) {
            whoClicked.playSound(LockMenuSounds.PAGE)
            // The dialog closes on the client after its callbacks run, opening the menu in the same tick would close it again
            val reopenLater: () -> Unit = {
                abyss.launch {
                    delay(1.ticks)
                    if (player.isOnline) reopen()
                }
            }
            // guiy reopens its menu over anything else the player has open, so it has to exit while the dialog is up.
            // Its close packet would also close the dialog, so the dialog waits until that went out
            owner.exit()
            abyss.launch {
                delay(DIALOG_DELAY_TICKS.ticks)
                if (player.isOnline) player.showDialog(addByNameDialog(
                    onSubmit = { name ->
                        addByName(messages, player, target, name)
                        reopenLater()
                    },
                    onBack = reopenLater,
                ))
            }
        }
    }
}

private fun addByName(messages: LockMessages, player: Player, target: EntryTarget, name: String) {
    if (name.isEmpty()) return
    val found = Bukkit.getPlayerExact(name) ?: Bukkit.getOfflinePlayerIfCached(name)
    when {
        found == null || (!found.isOnline && !found.hasPlayedBefore()) -> messages.error(player, messages.noSuchPlayer, unparsed("name", name))
        found.uniqueId == player.uniqueId -> messages.error(player, messages.cannotAddSelf)
        found.uniqueId in target.excluded -> messages.error(player, messages.alreadyOwner, unparsed("name", found.name.orEmpty()))
        else -> target.add(found.uniqueId)
    }
}

private fun dialogButton(label: String, callback: DialogActionCallback) =
    ActionButton.builder(lockText(label)).action(DialogAction.customClick(callback, ClickCallback.Options.builder().build())).build()

// Closing a dialog with escape sends nothing to the server, so the back button is the way to return to the menu
private fun addByNameDialog(onSubmit: (String) -> Unit, onBack: () -> Unit): Dialog = Dialog.create { builder ->
    val type = DialogType.confirmation(
        dialogButton("<green>Add") { response, _ -> onSubmit(response.getText(NAME_INPUT)?.trim().orEmpty()) },
        dialogButton("<gray>Back") { _, _ -> onBack() },
    )
    val base = DialogBase.builder(lockText("<gold>Add player to lock"))
        .afterAction(DialogBase.DialogAfterAction.CLOSE)
        .pause(false)
        .canCloseWithEscape(true)
        .inputs(listOf(DialogInput.text(NAME_INPUT, lockText("<gold>Player name")).width(200).maxLength(16).build()))
        .build()
    builder.empty().type(type).base(base)
}
