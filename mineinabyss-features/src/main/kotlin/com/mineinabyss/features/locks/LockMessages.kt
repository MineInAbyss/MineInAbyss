package com.mineinabyss.features.locks

import com.charleskorn.kaml.YamlComment
import com.mineinabyss.idofront.messaging.IdoLogging
import com.mineinabyss.idofront.textcomponents.IdofrontTextComponents
import com.mineinabyss.idofront.textcomponents.miniMsg
import kotlinx.serialization.Serializable
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Formatter
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player

@Serializable
class LockMessages(
    val errorPrefix: String = IdoLogging.MINECRAFT_ERROR_PREFIX,
    val successPrefix: String = IdoLogging.MINECRAFT_SUCCESS_PREFIX,
    val lockPlaced: String = "Locked! Use a lock item on it again to manage access",
    val alreadyLocked: String = "This is already locked by someone else",
    val protectedRegion: String = "You can't lock things in this area",
    val cannotManage: String = "You can't manage this lock",
    val locked: String = "This is locked!",
    val cannotBreak: String = "You are not allowed to break this!",
    val holdsUpLocked: String = "This holds up something locked!",
    val powersLockedTable: String = "This bookshelf powers a locked enchanting table!",
    val cutsOffLockedTable: String = "This would cut off a bookshelf powering a locked enchanting table!",
    val connectsToLockedCircuit: String = "This would connect to a redstone machine locked by <yellow><owner>",
    val unknownOwner: String = "someone else",
    val chestMerge: String = "You can't connect a chest to a locked one",
    val ownerNoGuild: String = "The owner is not in a guild",
    val noSuchPlayer: String = "No player named <yellow><name></yellow> has played here",
    val cannotAddSelf: String = "You can't add yourself",
    val alreadyOwner: String = "<yellow><name></yellow> already owns this lock",
    @YamlComment("<plural:'0#blocks|1#block|1<blocks'> picks a form by <count>, written as a Java ChoiceFormat")
    val select: SelectMessages = SelectMessages(),
    val padlockInfo: PadlockInfoMessages = PadlockInfoMessages(),
)

@Serializable
class SelectMessages(
    val started: String = "Select mode: right click to add or remove, left click to lock all, sneak + left click to cancel",
    val needLockItem: String = "You need another lock item to select more unlocked blocks",
    val limitReached: String = "You can't select more than <limit> at once",
    val lockedBlocks: String = "Locked <count> <plural:'0#blocks|1#block|1<blocks'>",
    val skippedBlocks: String = "<count> <plural:'0#blocks were|1#block was|1<blocks were'> skipped, you ran out of lock items",
    val cancelled: String = "<red>Selection cancelled",
    val noLockItemsLeft: String = "<red>Selection cancelled, no lock items left",
    val timedOut: String = "<red>Selection timed out",
    val status: String = "<gold><selected> selected <gray>/ <yellow><lock_items> locks",
)

@Serializable
class PadlockInfoMessages(
    val lockedBy: String = "<gray>Locked by <owner>",
    val player: String = "<white><name>",
    val self: String = "<gold><name>",
    val unknownPlayer: String = "Unknown",
    val more: String = "<dark_gray> +<count> more",
    val guildIcon: String = ":lock_guild:",
    val guildName: String = "<white><guild>",
)

internal fun lockText(template: String, vararg tags: TagResolver): Component =
    template.miniMsg(TagResolver.resolver(IdofrontTextComponents.globalResolver, *tags))

internal fun countTags(count: Int): TagResolver = TagResolver.resolver(Formatter.number("count", count), Formatter.choice("plural", count))

// An empty message is how a server turns one off
private fun send(message: String, prefix: String, tags: Array<out TagResolver>, deliver: (Component) -> Unit) {
    if (message.isNotEmpty()) deliver(lockText(prefix + message, *tags))
}

internal fun LockMessages.error(to: CommandSender?, message: String, vararg tags: TagResolver) = send(message, errorPrefix, tags) { to?.sendMessage(it) }
internal fun LockMessages.success(to: CommandSender, message: String, vararg tags: TagResolver) = send(message, successPrefix, tags, to::sendMessage)
internal fun LockMessages.info(to: CommandSender, message: String, vararg tags: TagResolver) = send(message, "", tags, to::sendMessage)
internal fun LockMessages.actionBar(to: Player, message: String, vararg tags: TagResolver) = send(message, "", tags, to::sendActionBar)
