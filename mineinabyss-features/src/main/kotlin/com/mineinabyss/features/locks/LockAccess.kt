package com.mineinabyss.features.locks

import com.mineinabyss.components.locks.LockData
import com.mineinabyss.components.locks.LockRole
import com.mineinabyss.features.guilds.database.GuildRank
import com.mineinabyss.features.guilds.extensions.getCachedGuildMembership
import com.mineinabyss.features.guilds.extensions.toOfflinePlayer
import org.bukkit.entity.Player

// Not under mineinabyss.lock, the node of the lock commands, so a wildcard grant of those never bypasses locks
private const val BYPASS_PERMISSION = "mineinabyss.locks.bypass"

// Ordered from least to most, has() compares with >=
internal enum class LockPermission { ACCESS, BREAK, MANAGE }

fun Player.canAccess(lock: LockData) = has(lock, LockPermission.ACCESS)
fun Player.canBreak(lock: LockData) = has(lock, LockPermission.BREAK)
fun Player.canManage(lock: LockData) = has(lock, LockPermission.MANAGE)

fun Player.canManage(holder: LockHolder) = holder.read()?.let(::canManage) == true

// A null player is the world, like fire, pistons or explosions
internal fun LockData?.protectsFrom(player: Player?) = this != null && player?.canBreak(this) != true

private fun Player.has(lock: LockData, required: LockPermission): Boolean {
    if (uniqueId == lock.owner || hasPermission(BYPASS_PERMISSION)) return true

    val direct = lock.players[uniqueId]?.permission
    return listOfNotNull(direct, guildPermission(lock)).any { it >= required }
}

private val LockRole.permission
    get() = when (this) {
        LockRole.ACCESS -> LockPermission.ACCESS
        LockRole.BREAK -> LockPermission.BREAK
    }

private fun Player.guildPermission(lock: LockData): LockPermission? {
    if (!lock.guildEnabled) return null

    val ownerGuild = lock.ownerGuildId() ?: return null
    val membership = getCachedGuildMembership()?.takeIf { it.guildId == ownerGuild } ?: return null

    return when (membership.rank) {
        GuildRank.MEMBER -> LockPermission.ACCESS
        GuildRank.STEWARD -> LockPermission.BREAK
        GuildRank.CAPTAIN, GuildRank.OWNER -> LockPermission.MANAGE
    }
}

internal fun LockData.ownerGuildId(): Int? = owner.toOfflinePlayer().getCachedGuildMembership()?.guildId
