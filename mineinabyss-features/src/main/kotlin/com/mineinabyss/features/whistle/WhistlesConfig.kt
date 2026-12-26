@file:UseSerializers(KeySerializer::class, DurationSerializer::class)

package com.mineinabyss.features.whistle

import com.mineinabyss.components.whistle.Whistle
import com.mineinabyss.geary.prefabs.PrefabKey
import com.mineinabyss.idofront.serialization.DurationSerializer
import com.mineinabyss.idofront.serialization.KeySerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import net.kyori.adventure.key.Key
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * @property item shows the rank of its holder up to black
 * @property whiteItem only for white whistles, in place of [item] while their inventory slot shows it
 * @property lore of the whistle in the inventory slot, where `<other>` is the one a right click changes to
 * @property ranks a rank missing here has a silent whistle
 */
@Serializable
class WhistlesConfig(
    val item: PrefabKey = PrefabKey.of("mineinabyss", "whistle"),
    val whiteItem: PrefabKey = PrefabKey.of("mineinabyss", "white_whistle"),
    val lore: List<String> = emptyList(),
    val ranks: Map<Whistle, WhistleSettings> = emptyMap(),
)

/**
 * @property range in blocks, others never hear it from further away than the server tracks players
 * @property cooldown also how long the whistle can be held at the lips
 */
@Serializable
class WhistleSettings(
    val name: String,
    val sound: Key,
    val range: Float = 32f,
    val cooldown: Duration = 5.seconds,
) {
    init {
        require(range > 0) { "The range of $name has to be above 0" }
        require(cooldown.isPositive()) { "The cooldown of $name has to be above 0" }
    }
}
