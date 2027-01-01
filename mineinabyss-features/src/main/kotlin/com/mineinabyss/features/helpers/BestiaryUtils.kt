package com.mineinabyss.features.helpers

import com.mineinabyss.components.guidebook.BestiaryRecords
import com.mineinabyss.components.guidebook.MobRecord
import com.mineinabyss.geary.papermc.tracking.entities.toGearyOrNull
import com.mineinabyss.geary.serialization.setPersisting
import org.bukkit.entity.Player

val Player.mobRecords: Map<String, MobRecord> get() = toGearyOrNull()?.get<BestiaryRecords>()?.mobs.orEmpty()

fun Player.editMobRecord(id: String, edit: MobRecord.() -> MobRecord) {
    val entity = toGearyOrNull() ?: return
    val records = mobRecords
    entity.setPersisting(BestiaryRecords(records + (id to (records[id] ?: MobRecord()).edit())))
}

fun Player.forgetMobs() {
    toGearyOrNull()?.setPersisting(BestiaryRecords())
}
