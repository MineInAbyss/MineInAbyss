package com.mineinabyss.features.goals.goalListener

import com.mineinabyss.geary.papermc.datastore.decodePrefabs
import com.mineinabyss.geary.papermc.toGeary
import com.mineinabyss.geary.papermc.tracking.entities.toGearyOrNull
import com.mineinabyss.features.goals.pairFact
import com.mineinabyss.geary.prefabs.PrefabKey
import io.lumine.mythic.api.skills.damage.DamageMetadata
import io.lumine.mythic.bukkit.BukkitAdapter
import io.lumine.mythic.bukkit.MythicBukkit
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.World
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import kotlin.jvm.optionals.getOrNull

fun Entity.killFactIds(): List<String> = buildList {
    if (Bukkit.getPluginManager().isPluginEnabled("MythicMobs"))  {
        MythicBukkit.inst().mobManager.getActiveMob(this@killFactIds.uniqueId).getOrNull()?.type?.internalName?.let { add("mm:$it") }
    }
    add(type.key.asString())
}

fun ItemStack.itemFactIds(world: World): List<String> = buildList {
    with(world.toGeary()) {
        persistentDataContainer.decodePrefabs().forEach { add(it.full) }
    }
    add(type.key.asString())
}

fun Entity.skillWeapon(attacker: Player): ItemStack? {
    if (!Bukkit.getPluginManager().isPluginEnabled("MythicMobs")) return null
    val damage = BukkitAdapter.adapt(this).getMetadata("skill-damage").getOrNull() as? DamageMetadata ?: return null
    if (damage.damager.entity.uniqueId != attacker.uniqueId) return null
    return damage.damagerItem?.let(BukkitAdapter::adapt)
}

fun entityHitFactIds(weapon: ItemStack?, victim: Entity, world: World): List<String> {
    val weapons = weapon?.itemFactIds(world) ?: listOf(Material.AIR.key.asString())
    val targets = victim.killFactIds()
    return weapons.flatMap { w -> targets.map { t -> pairFact(w, t) } }
}
