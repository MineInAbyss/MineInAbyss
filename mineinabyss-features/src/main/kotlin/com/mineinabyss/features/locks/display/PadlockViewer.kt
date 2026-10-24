package com.mineinabyss.features.locks.display

import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.features.locks.BlockKey
import com.mineinabyss.features.locks.GroupKey
import com.mineinabyss.features.locks.LockKey
import org.bukkit.entity.Player
import java.util.*

internal const val CLICK_COOLDOWN_TICKS = 4

/** @param blocks the locked blocks the padlock stands for, empty for an entity */
internal class Padlock(val id: Int, val spot: PadlockSpot, val accessible: Boolean, val blocks: List<BlockKey>)

internal class PadlockInfo(val key: LockKey, val id: Int)

internal class PadlockViewer(val player: Player, val worldId: UUID, var holdingLock: Boolean = false) {
    val padlocks = mutableMapOf<LockKey, Padlock>()
    val byChunk = mutableMapOf<Long, MutableSet<LockKey>>()
    val memberOf = mutableMapOf<BlockKey, GroupKey>()

    val outlines = mutableMapOf<BlockKey, Int>()
    val hitboxes = mutableMapOf<LockKey, Int>()
    var info: PadlockInfo? = null
    var lastClickTick = -CLICK_COOLDOWN_TICKS

    fun track(key: LockKey, padlock: Padlock) {
        padlocks[key] = padlock
        key.chunkKey?.let { byChunk.getOrPut(it) { mutableSetOf() } += key }
        if (key is GroupKey) padlock.blocks.forEach { memberOf[it] = key }
    }

    fun hide(keys: Collection<LockKey>) {
        val ids = buildList {
            for (key in keys) {
                val padlock = padlocks.remove(key) ?: continue
                add(padlock.id)
                key.chunkKey?.let { byChunk[it]?.remove(key) }
                if (key is GroupKey) padlock.blocks.forEach { member ->
                    memberOf.remove(member)
                    outlines.remove(member)?.let(::add)
                }
                hitboxes.remove(key)?.let(::add)
                info?.takeIf { it.key == key }?.let {
                    add(it.id)
                    info = null
                }
            }
        }

        ClientEntities.remove(player, ids)
    }

    fun clearHitboxes() {
        val ids = hitboxes.values + outlines.values
        hitboxes.clear()
        outlines.clear()
        ClientEntities.remove(player, ids)
    }

    fun clearInfo() {
        val id = info?.id ?: return
        info = null
        ClientEntities.remove(player, listOf(id))
    }

    fun removeAll() = ClientEntities.remove(player, padlocks.values.map { it.id } + hitboxes.values + outlines.values + listOfNotNull(info?.id))
}
