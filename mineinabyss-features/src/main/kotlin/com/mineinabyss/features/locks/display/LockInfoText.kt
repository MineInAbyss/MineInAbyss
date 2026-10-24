package com.mineinabyss.features.locks.display

import com.mineinabyss.components.locks.LockData
import com.mineinabyss.features.guilds.extensions.GuildMembershipCache
import com.mineinabyss.features.helpers.cachedPlayerName
import com.mineinabyss.features.locks.*
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.`object`.ObjectContents
import org.bukkit.entity.Player
import java.util.*

private const val MAX_SHOWN_PLAYERS = 12

internal fun lockInfoText(viewer: Player, lock: LockData, messages: PadlockInfoMessages): Component {
    val lines = buildList {
        add(lockText(messages.lockedBy, Placeholder.component("owner", playerComponent(lock.owner, viewer, messages))))
        if (!viewer.canAccess(lock)) return@buildList

        lock.ownerGuildId()?.takeIf { lock.guildEnabled }?.let(GuildMembershipCache::name)?.let { guild ->
            // The glyph's font carries over to child components, so the guild name has to be a sibling
            add(Component.textOfChildren(lockText(messages.guildIcon), Component.space(), lockText(messages.guildName, Placeholder.unparsed("guild", guild))))
        }

        lock.players.keys.ifNotEmpty { uuids ->
            val players = Component.join(JoinConfiguration.commas(true), uuids.take(MAX_SHOWN_PLAYERS).map { playerComponent(it, viewer, messages) })
            val rest = uuids.size - MAX_SHOWN_PLAYERS
            add(if (rest > 0) players.append(lockText(messages.more, countTags(rest))) else players)
        }
    }

    return Component.join(JoinConfiguration.newlines(), lines)
}

private fun playerComponent(uuid: UUID, viewer: Player, messages: PadlockInfoMessages): Component {
    val name = cachedPlayerName(uuid) ?: messages.unknownPlayer
    val head = Component.`object`(ObjectContents.playerHead().id(uuid).build())
    val text = lockText(if (uuid == viewer.uniqueId) messages.self else messages.player, Placeholder.unparsed("name", name))
    return Component.textOfChildren(head, Component.space(), text)
}

private inline fun <C : Collection<*>> C.ifNotEmpty(block: (C) -> Unit) {
    if (isNotEmpty()) block(this)
}
