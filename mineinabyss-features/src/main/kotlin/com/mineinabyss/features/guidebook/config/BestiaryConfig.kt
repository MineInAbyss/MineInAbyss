package com.mineinabyss.features.guidebook.config

import com.mineinabyss.components.guidebook.MobRecord
import com.mineinabyss.idofront.serialization.StringsSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.Serializable

/**
 * @property blueprint The one named like the id of the mob when empty
 * @property width What it takes up while it turns, in blocks like [height]
 * @property base How far its lowest point is above its feet, below 0 for wings that reach under them
 * @property hidden Bones a wild one does not show, like its saddle
 * @property animation Played on repeat, without one it stands still
 */
@Serializable
class MobModel(
    @EncodeDefault(Mode.NEVER) val blueprint: String? = null,
    val width: Double,
    val height: Double,
    @EncodeDefault(Mode.NEVER) val base: Double = 0.0,
    @EncodeDefault(Mode.NEVER) val hidden: Set<String> = emptySet(),
    @EncodeDefault(Mode.NEVER) val animation: String? = null,
) {
    init {
        require(width > 0 && height > 0) { "A bestiary model needs a width and height above 0, got $width and $height" }
    }
}

/** Either is enough, and without both nothing is needed */
@Serializable
class MobCondition(
    @EncodeDefault(Mode.NEVER) val seen: Int? = null,
    @EncodeDefault(Mode.NEVER) val kills: Int? = null,
) {
    fun isMet(record: MobRecord?): Boolean {
        if (seen == null && kills == null) return true

        val (timesSeen, timesKilled) = record ?: MobRecord()
        return seen != null && timesSeen >= seen || kills != null && timesKilled >= kills
    }
}

/**
 * @property entry Its model and where it lives, without it the page does not open
 * @property stats Name, danger, health and drops
 */
@Serializable
class MobUnlocks(
    val entry: MobCondition = MobCondition(seen = 1),
    val stats: MobCondition = MobCondition(kills = 1),
    val lore: MobCondition = MobCondition(kills = 10),
) {
    fun areMet(record: MobRecord?) = entry.isMet(record) && stats.isMet(record) && lore.isMet(record)
}

/**
 * @property types What counts as this mob, like mm:stinger for the MythicMobs mob stinger. The one named like its id when empty
 * @property drops Geary item prefab keys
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
    @EncodeDefault(Mode.NEVER) val types: @Serializable(StringsSerializer::class) List<String> = emptyList(),
    val drops: @Serializable(StringsSerializer::class) List<String> = emptyList(),
    val behaviour: String = "",
    val model: MobModel,
    @EncodeDefault(Mode.NEVER) val buttons: List<GuideButton> = emptyList(),
) {
    init {
        requireColors(color)
    }
}

/**
 * How much of the bestiary a player has recorded, which a creature is once all of it is unlocked
 * @property total Names the line over every layer
 * @property count Right of the name, {done}, {total} and {percent} are filled in
 * @property complete Takes the place of count once nothing is missing
 * @property seal Hover text of the seal a layer without anything missing gets
 * @property color Of the line over every layer, the other one has the color of its layer
 */
@Serializable
class CompletionStyle(
    val total: String = "Whole bestiary",
    val count: String = "{done} of {total}, {percent}%",
    val complete: String = "<gradient:#c4553a:#d9a520:#2f8f96><b>100%",
    val seal: String = "<gradient:#c4553a:#d9a520:#2f8f96><b>Complete",
    val color: String = "#ffc94a",
) {
    init {
        requireColors(color)
    }
}

/**
 * Second line of the tooltip in the gallery
 * @property unseen Before a creature's entry is unlocked
 * @property nameless Before its name is
 * @property kills Before its lore is, {done} and {total} are filled in
 */
@Serializable
class MobHints(
    val unseen: String = "<gray>Not seen yet",
    val nameless: String = "<gray>Not killed yet",
    val kills: String = "<gray>{done} of {total} kills",
    val recorded: String = "<green>Recorded",
)

/**
 * @property defaultLayer Shown to players outside every layer, the first layer they have been to when unset or not reached yet
 */
@Serializable
class BestiaryConfig(
    val title: String = "Bestiary",
    @EncodeDefault(Mode.NEVER) val defaultLayer: String? = null,
    val hostilities: Map<String, String> = emptyMap(),
    val unlocks: MobUnlocks = MobUnlocks(),
    val completion: CompletionStyle = CompletionStyle(),
    val hints: MobHints = MobHints(),
    val mobs: List<MobEntry> = emptyList(),
    val empty: String = "<i>No creatures match.",
    val undiscovered: String = "<i>Creatures are recorded here once you have been to their layer.",
    val unknown: String = "???",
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
