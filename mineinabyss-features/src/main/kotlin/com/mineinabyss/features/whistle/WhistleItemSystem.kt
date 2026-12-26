package com.mineinabyss.features.whistle

import com.mineinabyss.geary.helpers.parent
import com.mineinabyss.geary.modules.WorldScoped
import com.mineinabyss.geary.modules.observe
import com.mineinabyss.geary.observers.events.OnSet
import com.mineinabyss.geary.systems.query.query
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

/** Added to items that look and sound like the whistle rank of whoever holds them */
@Serializable
@SerialName("mineinabyss:show_whistle_rank")
class ShowWhistleRank

// Geary resets items to their prefab whenever it loads them, so the rank has to go back on each time
fun WorldScoped.createWhistleRankSystem(whistles: WhistlesModule) = observe<OnSet>()
    .involving(query<ShowWhistleRank, ItemStack>())
    .exec { (_, item) -> entity.parent?.get<Player>()?.let { whistles.showRank(item, it) } }
