package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.components.guidebook.MobRecord
import com.mineinabyss.features.guidebook.config.MobEntry
import com.mineinabyss.features.guidebook.config.MobUnlocks
import com.ticxo.modelengine.api.generator.blueprint.ModelBlueprint

/** Sharp is between the text and [GuideAssets.BLURRED_FROM], blurred between that and [GuideAssets.BEHIND_PAGE_FROM] */
enum class MobLook(val depth: Double, val reach: Double) {
    UNKNOWN(2.8, 0.3),
    SEEN(2.8, 0.3),
    KILLED(2.2, 0.2),
    COMPLETE(2.2, 0.2),
}

/** A mob with what a player has unlocked of it, which the config allows in any order */
class Creature(val mob: MobEntry, val blueprint: ModelBlueprint, unlocks: MobUnlocks, record: MobRecord?) {
    val kills = record?.kills ?: 0
    val hasEntry = unlocks.entry.isMet(record)
    val hasStats = unlocks.stats.isMet(record)
    val hasLore = unlocks.lore.isMet(record)
    val look = when {
        !hasEntry -> MobLook.UNKNOWN
        !hasStats -> MobLook.SEEN
        !hasLore -> MobLook.KILLED
        else -> MobLook.COMPLETE
    }
}
