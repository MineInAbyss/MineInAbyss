package com.mineinabyss.features.locks.menus

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.mineinabyss.components.editPlayerData
import com.mineinabyss.components.locks.LockData
import com.mineinabyss.components.locks.LockRole
import com.mineinabyss.components.locks.LockToggle
import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.features.locks.*
import org.bukkit.entity.Player
import java.util.*

/** @property presentIn how many of the edited locks contain this entry, always 1 for the template */
internal data class EntryView(val id: UUID, val roles: Set<LockRole>, val presentIn: Int)

internal interface EntryTarget {
    val entries: List<EntryView>
    val total: Int
    val excluded: Set<UUID>

    fun setRole(id: UUID, role: LockRole)

    fun add(id: UUID)

    fun remove(id: UUID)
}

private class EditedLock(val holder: LockHolder, val data: LockData)

internal class LockSelection(private val locks: LocksModule, private val player: Player, holders: List<LockHolder>) : EntryTarget {
    private var edited by mutableStateOf(read(holders))

    val holders: List<LockHolder> get() = edited.map { it.holder }
    val data: List<LockData> get() = edited.map { it.data }
    val isEmpty get() = edited.isEmpty()
    override val total get() = edited.size

    override val entries: List<EntryView>
        get() = data.flatMap { it.players.entries }
            .groupBy({ it.key }, { it.value })
            .map { (id, roles) -> EntryView(id, roles.toSet(), roles.size) }

    override val excluded: Set<UUID> get() = data.mapTo(mutableSetOf()) { it.owner }

    val toggles: Set<LockToggle> get() = holders.flatMapTo(mutableSetOf()) { locks.lockables.togglesFor(it) }

    fun toggle(toggle: LockToggle) {
        val target = state(toggle) != true
        edit({ toggle in locks.lockables.togglesFor(it) }) { it.withToggle(toggle, target) }
    }

    fun state(toggle: LockToggle): Boolean? =
        state { holder, lock -> if (toggle in locks.lockables.togglesFor(holder)) lock.isOn(toggle) else null }

    /** @return false if no lock could use the guild, because none of their owners are in one */
    fun toggleGuild(): Boolean {
        if (data.isNotEmpty() && data.all { it.guildEnabled }) {
            edit { it.copy(guildEnabled = false) }
            return true
        }

        var enabledAny = false
        edit { lock ->
            if (lock.ownerGuildId() == null) return@edit lock
            enabledAny = true
            lock.copy(guildEnabled = true)
        }
        return enabledAny
    }

    override fun setRole(id: UUID, role: LockRole) = edit {
        if (id !in it.players) it else it.copy(players = it.players + (id to role))
    }

    override fun add(id: UUID) = edit {
        if (id == it.owner || id in it.players) it else it.copy(players = it.players + (id to LockRole.ACCESS))
    }

    override fun remove(id: UUID) = edit { it.copy(players = it.players - id) }

    /** @return null when the locks disagree, locks where [flag] returns null are left out */
    fun state(flag: (LockHolder, LockData) -> Boolean?): Boolean? = edited.mapNotNull { flag(it.holder, it.data) }.toSet().singleOrNull()

    /** Reads every lock fresh before changing it, so edits from other viewers are not overwritten */
    fun edit(applies: (LockHolder) -> Boolean = { true }, transform: (LockData) -> LockData) {
        holders.mapNotNull { it.refreshed() }.filter(applies).forEach { holder ->
            val current = holder.read()?.takeIf { player.canManage(it) } ?: return@forEach
            val updated = transform(current).takeIf { it != current } ?: return@forEach
            holder.write(updated)
            locks.padlocks.refresh(holder)
        }
        edited = read(holders)
    }

    private fun read(holders: List<LockHolder>) = holders.mapNotNull { it.refreshed() }.distinctBy { it.key }.mapNotNull { holder ->
        holder.read()?.takeIf { player.canManage(it) }?.let { EditedLock(holder, it) }
    }
}

internal class TemplateTarget(private val player: Player) : EntryTarget {
    private var template by mutableStateOf(player.playerDataOrNull?.lockData?.lockTemplate.orEmpty())

    override val entries: List<EntryView>
        get() = template.map { (id, role) -> EntryView(id, setOf(role), 1) }
    override val total = 1
    override val excluded: Set<UUID> = setOf(player.uniqueId)

    override fun setRole(id: UUID, role: LockRole) = edit { it + (id to role) }

    override fun add(id: UUID) = edit { if (id in it) it else it + (id to LockRole.ACCESS) }

    override fun remove(id: UUID) = edit { it - id }

    private fun edit(transform: (Map<UUID, LockRole>) -> Map<UUID, LockRole>) {
        template = player.editPlayerData {
            (transform(lockData.lockTemplate) - player.uniqueId).also { lockData.lockTemplate = it }
        }
    }
}
