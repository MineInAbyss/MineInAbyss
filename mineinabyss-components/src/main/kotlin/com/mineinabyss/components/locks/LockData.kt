package com.mineinabyss.components.locks

import com.mineinabyss.geary.modules.WorldScoped
import com.mineinabyss.geary.papermc.datastore.decode
import com.mineinabyss.geary.papermc.datastore.encode
import com.mineinabyss.geary.papermc.datastore.encodeComponentsTo
import com.mineinabyss.geary.papermc.datastore.remove
import com.mineinabyss.geary.papermc.tracking.entities.toGeary
import com.mineinabyss.geary.papermc.tracking.entities.toGearyOrNull
import com.mineinabyss.geary.papermc.withGeary
import com.mineinabyss.geary.serialization.setPersisting
import com.mineinabyss.idofront.serialization.UUIDSerializer
import io.papermc.paper.persistence.PersistentDataContainerView
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.bukkit.block.Block
import org.bukkit.block.TileState
import org.bukkit.craftbukkit.block.CraftBlockEntityState
import org.bukkit.entity.Entity
import org.bukkit.persistence.PersistentDataContainer
import java.util.*

@Serializable
enum class LockRole { ACCESS, BREAK }

@Serializable
enum class LockToggle { ITEM_INPUT, ITEM_OUTPUT, REDSTONE, COMPARATOR }

@Serializable
@SerialName("mineinabyss:lock_data")
data class LockData(
    val owner: @Serializable(with = UUIDSerializer::class) UUID,
    val players: Map<@Serializable(with = UUIDSerializer::class) UUID, LockRole> = emptyMap(),
    val publicUse: Boolean? = null,
    val guildEnabled: Boolean = false,
    val toggles: Set<LockToggle> = emptySet(),
) {
    fun isOn(toggle: LockToggle): Boolean = toggle in toggles

    fun withToggle(toggle: LockToggle, on: Boolean): LockData = copy(toggles = if (on) toggles + toggle else toggles - toggle)
}

context(world: WorldScoped)
fun PersistentDataContainerView.decodeLock(): LockData? = decode<LockData>()

context(world: WorldScoped)
fun PersistentDataContainer.writeLock(data: LockData?) {
    if (data == null) remove<LockData>() else encode(data)
}

val TileState.lockData: LockData? get() = withGeary { persistentDataContainer.decodeLock() }

/**
 * Writes into the live block entity, since update() on a snapshot would reload its whole contents.
 * setChanged is what marks the chunk for saving
 */
fun Block.writeTileLock(data: LockData?): Boolean {
    val state = getState(false) as? TileState ?: return false
    state.withGeary { it.persistentDataContainer.writeLock(data) }
    (state as? CraftBlockEntityState<*>)?.blockEntity?.setChanged()
    return true
}

var Entity.lockData: LockData?
    get() = toGearyOrNull()?.get<LockData>()
    set(data) {
        val gearyEntity = toGeary()
        if (data == null) {
            gearyEntity.remove<LockData>()
            withGeary { persistentDataContainer.writeLock(null) }
        } else gearyEntity.setPersisting(data)
        gearyEntity.encodeComponentsTo(persistentDataContainer)
    }
