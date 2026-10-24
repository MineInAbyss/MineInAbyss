package com.mineinabyss.features.locks

import com.mineinabyss.cartridge.region.RegionFlag
import com.mineinabyss.cartridge.region.Regions
import com.mineinabyss.features.abyss
import org.bukkit.entity.Player

// A lock claims what it is on and keeps others from breaking it, so it takes the rights to both use and build there
private val REQUIRED_FLAGS = listOf(RegionFlag.INTERACT, RegionFlag.BLOCK_PLACE, RegionFlag.BLOCK_BREAK)

/**
 * Region bypass permissions and membership count, see [Regions.isAllowed].
 * A location outside every region is allowed, a failing lookup is logged and allowed
 */
internal fun Player.mayLock(holder: LockHolder): Boolean {
    val locations = when (holder) {
        is BlockLockHolder -> holder.blocks.map { it.location }
        is EntityLockHolder -> listOf(holder.entity.location)
    }

    return runCatching {
        val regions = Regions.regions()
        locations.all { location -> REQUIRED_FLAGS.all { regions.isAllowed(this, location, it) } }
    }.getOrElse {
        abyss.logger.w("Region check for locking at ${locations.first()} failed, allowing it: $it")
        true
    }
}
