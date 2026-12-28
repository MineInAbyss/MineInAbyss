package com.mineinabyss.features.goals

import com.mineinabyss.features.regioncontexts.CartridgeRegionLookup
import com.mineinabyss.geary.papermc.spawning.locations.RegionService
import com.mineinabyss.idofront.plugin.Services
import org.bukkit.Location

object GoalRegions {
    private val cartridge by lazy { CartridgeRegionLookup.create() }

    fun at(location: Location): Set<String> =
        cartridge?.namesAt(location).orEmpty() + Services.getOrNull<RegionService>()?.regionsAt(location).orEmpty()
}
