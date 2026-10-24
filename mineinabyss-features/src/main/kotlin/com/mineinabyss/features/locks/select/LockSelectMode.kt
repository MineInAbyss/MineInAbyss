package com.mineinabyss.features.locks.select

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.components.locks.LockData
import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.features.locks.*
import com.mineinabyss.idofront.time.ticks
import kotlinx.coroutines.delay
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import org.bukkit.GameMode
import org.bukkit.entity.Player
import java.util.*
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private val IDLE_TIMEOUT = 60.seconds

class LockSelectMode(private val locks: LocksModule) {
    private class Selected(val holder: LockHolder, val wasLocked: Boolean, val outlineId: Int)

    private class Session(val player: Player) {
        val selected = mutableMapOf<LockKey, Selected>()
        var lastActivity = TimeSource.Monotonic.markNow()

        val newLockCount get() = selected.values.count { !it.wasLocked }
    }

    private val sessions = mutableMapOf<UUID, Session>()
    private val refreshing = mutableSetOf<UUID>()

    private val messages get() = locks.messages
    private val selectLimit get() = locks.config.selectLimit

    fun isSelecting(player: Player) = player.uniqueId in sessions

    fun toggle(player: Player, holders: List<LockHolder>) {
        val existing = sessions[player.uniqueId]
        existing?.lastActivity = TimeSource.Monotonic.markNow()

        if (existing != null && holders.all { it.key in existing.selected }) {
            ClientEntities.remove(player, holders.mapNotNull { existing.selected.remove(it.key)?.outlineId })
            return sendStatus(existing)
        }

        var session = existing
        for (holder in holders) {
            if (session != null && holder.key in session.selected) continue

            val lock = holder.read()
            if (lock == null && locks.deniesLocking(player, holder)) break
            if (!canSelect(player, session, lock)) break

            if (session == null) session = startSession(player)
            select(session, holder, lock)
        }

        session?.let(::sendStatus)
    }

    private fun canSelect(player: Player, session: Session?, lock: LockData?): Boolean {
        when {
            lock != null && !player.canManage(lock) -> messages.error(player, messages.cannotManage)
            (session?.selected?.size ?: 0) >= selectLimit -> messages.error(player, messages.select.limitReached, unparsed("limit", "$selectLimit"))
            lock == null && !hasSpareLockItem(player, session) -> messages.error(player, messages.select.needLockItem)
            else -> return true
        }

        return false
    }

    private fun hasSpareLockItem(player: Player, session: Session?): Boolean =
        player.gameMode == GameMode.CREATIVE || locks.countLockItems(player) > (session?.newLockCount ?: 0)

    private fun startSession(player: Player): Session = Session(player).also {
        sessions[player.uniqueId] = it
        messages.info(player, messages.select.started)
    }

    /** @return true when the click finished or cancelled a selection and must not do anything else */
    fun handleLeftClick(player: Player): Boolean {
        if (!isSelecting(player) || !locks.isHoldingLockItem(player)) return false

        if (player.isSneaking) cancel(player) else finish(player)
        return true
    }

    private fun finish(player: Player) {
        val session = takeSession(player) ?: return
        val holders = mutableListOf<LockHolder>()
        var locked = 0
        var missingItems = 0
        var regionDenied = 0
        val template by lazy { locks.templateFor(player) }

        for (selected in session.selected.values) {
            val holder = selected.holder.refreshed()
                ?.takeIf { it !is BlockLockHolder || locks.lockables.isLockable(it.primary) }
                ?: continue
            val lock = holder.read()
            when {
                lock != null -> if (player.canManage(lock)) holders += holder
                !player.mayLock(holder) -> regionDenied++
                !locks.consumeLockItem(player) -> missingItems++
                else -> {
                    locks.lockWith(holder, template)
                    holders += holder
                    locked++
                }
            }
        }

        if (locked > 0) messages.success(player, messages.select.lockedBlocks, countTags(locked))
        if (missingItems > 0) messages.error(player, messages.select.skippedBlocks, countTags(missingItems))
        if (regionDenied > 0) messages.error(player, messages.protectedRegion)
        if (locked == 0 && holders.isNotEmpty()) locks.openMenu(player, holders)
    }

    // A tick later, the inventory has not settled when its events fire
    fun refreshLater(player: Player) {
        if (!isSelecting(player) || !refreshing.add(player.uniqueId)) return

        abyss.launch {
            delay(1.ticks)
            refreshing.remove(player.uniqueId)
            val session = sessions[player.uniqueId] ?: return@launch

            val outOfLockItems = locks.countLockItems(player) == 0 && player.gameMode != GameMode.CREATIVE
            if (outOfLockItems) cancel(player, messages.select.noLockItemsLeft) else sendStatus(session)
        }
    }

    fun cancel(player: Player, reason: String = messages.select.cancelled) {
        takeSession(player) ?: return

        messages.actionBar(player, reason)
    }

    fun tick() {
        sessions.values.toList().forEach { session ->
            when {
                !session.player.isOnline -> endSession(session.player)
                session.lastActivity.elapsedNow() > IDLE_TIMEOUT -> cancel(session.player, messages.select.timedOut)
                else -> sendStatus(session)
            }
        }
    }

    fun endAll() {
        sessions.values.toList().forEach { endSession(it.player) }
    }

    fun endSession(player: Player) {
        takeSession(player)
    }

    private fun takeSession(player: Player): Session? {
        val session = sessions.remove(player.uniqueId) ?: return null
        ClientEntities.remove(player, session.selected.values.map { it.outlineId })
        return session
    }

    private fun select(session: Session, holder: LockHolder, lock: LockData?) {
        val player = session.player
        val color = if (lock == null) SelectionOutline.NEW_LOCK_COLOR else SelectionOutline.MANAGED_LOCK_COLOR
        val outline = when (holder) {
            is BlockLockHolder -> SelectionOutline.show(player, holder.blocks, color)
            // Furniture has an empty bounding box of its own
            is EntityLockHolder -> SelectionOutline.show(player, locks.lockables.claim(holder)?.bounds ?: holder.box, color)
        }

        session.selected[holder.key] = Selected(holder, wasLocked = lock != null, outlineId = outline)
    }

    private fun sendStatus(session: Session) {
        val lockItems = locks.countLockItems(session.player)
        messages.actionBar(session.player, messages.select.status, unparsed("selected", "${session.selected.size}"), unparsed("lock_items", "$lockItems"))
    }
}
