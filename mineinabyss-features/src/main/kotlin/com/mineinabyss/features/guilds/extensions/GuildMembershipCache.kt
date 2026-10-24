package com.mineinabyss.features.guilds.extensions

import com.google.common.cache.Cache
import com.google.common.cache.CacheBuilder
import com.mineinabyss.features.guilds.database.GuildRank
import org.bukkit.OfflinePlayer
import java.time.Duration
import java.util.*
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.jvm.optionals.getOrNull

data class GuildMembership(val guildId: Int, val rank: GuildRank)

/** Guild writes in this package invalidate it, the expiry only covers changes made outside of them */
object GuildMembershipCache {
    private val entries: Cache<UUID, Optional<GuildMembership>> = CacheBuilder.newBuilder().expireAfterWrite(Duration.ofSeconds(5)).build()
    private val names = ConcurrentHashMap<Int, GuildName>()

    /** Called with the player whose membership changed, null when every player's may have */
    val listeners = CopyOnWriteArrayList<(UUID?) -> Unit>()

    fun get(player: OfflinePlayer): GuildMembership? =
        entries.get(player.uniqueId) { Optional.ofNullable(player.getGuildMembership()) }.getOrNull()

    /** Guild names change only through a rename, which calls [invalidateName], so they are kept without expiry */
    fun name(guildId: Int): GuildName? = names.getOrPut(guildId) { getGuildNameById(guildId) ?: return null }

    fun invalidateName(guildId: Int) {
        names.remove(guildId)
    }

    fun invalidate(player: UUID) {
        entries.invalidate(player)
        listeners.forEach { it(player) }
    }

    fun invalidateAll() {
        entries.invalidateAll()
        names.clear()
        listeners.forEach { it(null) }
    }
}

fun OfflinePlayer.getCachedGuildMembership(): GuildMembership? = GuildMembershipCache.get(this)
