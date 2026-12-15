package com.mineinabyss.features.guidebook.config

import com.mineinabyss.idofront.serialization.StringsSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.Serializable

/**
 * @property drops Geary item prefab keys
 * @property card Post effect covering the whole right page, used instead of the image slot
 */
@Serializable
class MobEntry(
    val id: String,
    val name: String,
    val color: String,
    val layers: @Serializable(StringsSerializer::class) List<String>,
    val hostility: String,
    val danger: Int,
    val health: Int,
    val drops: @Serializable(StringsSerializer::class) List<String> = emptyList(),
    val behaviour: String = "",
    @EncodeDefault(Mode.NEVER) val image: String? = null,
    @EncodeDefault(Mode.NEVER) val card: String? = null,
    @EncodeDefault(Mode.NEVER) val buttons: List<GuideButton> = emptyList(),
) {
    init {
        requireColors(color)
    }
}

/** @property defaultLayer Shown to players outside every layer, the first layer when unset */
@Serializable
class BestiaryConfig(
    val title: String = "Bestiary",
    @EncodeDefault(Mode.NEVER) val defaultLayer: String? = null,
    val hostilities: Map<String, String> = emptyMap(),
    val mobs: List<MobEntry> = emptyList(),
    val empty: String = "<i>No creatures match.",
    val located: String = "LOCATED",
    val danger: String = "DANGER",
    val drops: String = "DROPS",
    val healthIcon: String = "♥",
    val star: String = "★",
    val maxDanger: Int = 5,
) {
    init {
        require(maxDanger > 0) { "Bestiary maxDanger must be positive" }
        mobs.forEach {
            require(it.hostility in hostilities) { "Mob ${it.id} has unknown hostility ${it.hostility}" }
            require(it.danger in 0..maxDanger) { "Mob ${it.id} danger ${it.danger} is outside 0..$maxDanger" }
        }
    }
}
