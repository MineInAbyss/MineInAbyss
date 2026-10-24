package com.mineinabyss.features.locks.nexo

import com.mineinabyss.components.locks.Lockable
import com.mineinabyss.features.locks.CustomLockables
import com.mineinabyss.features.locks.boxAt
import com.mineinabyss.features.locks.lockOrigin
import com.mineinabyss.geary.papermc.toGeary
import com.mineinabyss.geary.prefabs.PrefabKey
import com.mineinabyss.geary.prefabs.entityOfOrNull
import com.nexomc.nexo.api.NexoBlocks
import com.nexomc.nexo.api.NexoFurniture
import com.nexomc.nexo.mechanics.custom_block.noteblock.NoteBlockMechanic
import com.nexomc.nexo.mechanics.furniture.FurnitureMechanic
import org.bukkit.World
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.ItemDisplay
import org.bukkit.util.BoundingBox

class NexoLockables : CustomLockables {
    override fun claim(block: Block): CustomLockables.Claim? {
        val mechanic = NexoBlocks.customBlockMechanic(block) ?: return null

        // Every rotation of a directional block is its own Nexo block, the prefab is the block players hold
        val id = (mechanic as? NoteBlockMechanic)?.directional?.parentMechanic?.itemID ?: mechanic.itemID
        val settings = settingsOf(id, block.world)
        return CustomLockables.Claim(settings) {
            settings?.hitbox?.boxAt(block.lockOrigin, 0.0)
        }
    }

    override fun claim(entity: Entity): CustomLockables.Claim? {
        if (entity !is ItemDisplay) return null

        val mechanic = NexoFurniture.furnitureMechanic(entity) ?: return null
        val settings = settingsOf(mechanic.itemID, entity.world)
        return CustomLockables.Claim(settings) {
            settings?.hitbox?.boxAt(entity.lockOrigin, entity.yaw.toDouble()) ?: furnitureBounds(entity, mechanic)
        }
    }

    private fun furnitureBounds(entity: ItemDisplay, mechanic: FurnitureMechanic): BoundingBox {
        val hitbox = mechanic.hitbox
        val location = entity.location
        val yaw = location.yaw

        // The location lists are built from the same sets in the same order, so they pair up with their hitboxes
        val barriers = hitbox.barrierLocations(location, yaw).map { BoundingBox.of(it.block) }
        val interactions = hitbox.interactions.zip(hitbox.interactionLocations(location, yaw)).map { (interaction, at) ->
            val half = interaction.width / 2.0
            BoundingBox(at.x - half, at.y, at.z - half, at.x + half, at.y + interaction.height, at.z + half)
        }
        val shulkers = hitbox.shulkers.zip(hitbox.shulkerLocations(location, yaw)).map { (shulker, at) -> shulker.boundingBox(at) }
        val ghasts = hitbox.ghasts.zip(hitbox.ghastLocations(location, yaw)).map { (ghast, at) -> ghast.boundingBox(at) }

        return (barriers + interactions + shulkers + ghasts).reduceOrNull(BoundingBox::union) ?: BoundingBox.of(location.block)
    }

    /**
     * The prefab Geary registered [nexoId] from, Geary turns prefab namespace:key into the Nexo id namespace_key.
     * Namespaces here never contain an underscore, so the first one splits them
     */
    private fun settingsOf(nexoId: String, world: World): Lockable? {
        val key = PrefabKey.ofOrNull(nexoId.replaceFirst('_', ':')) ?: return null
        return with(world.toGeary()) { entityOfOrNull(key)?.get<Lockable>() }
    }
}
