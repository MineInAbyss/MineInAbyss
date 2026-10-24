package com.mineinabyss.features.locks

import com.mineinabyss.components.locks.LockData
import com.mineinabyss.components.locks.LockMode
import com.mineinabyss.components.locks.LockToggle
import com.mineinabyss.components.locks.Lockable
import com.mineinabyss.features.abyss
import org.bukkit.*
import org.bukkit.block.Block
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.ItemFrame
import org.bukkit.util.BoundingBox

/** Takes precedence over the vanilla type rules, so a custom note block is not treated as a note block */
interface CustomLockables {
    fun claim(block: Block): Claim?

    fun claim(entity: Entity): Claim?

    /**
     * @property settings null when the custom block or entity is not lockable
     * @property bounds what players see of it when its own shape does not tell, like a furniture's empty display entity box, null to use its own shape
     */
    class Claim(val settings: Lockable?, bounds: () -> BoundingBox? = { null }) {
        val bounds: BoundingBox? by lazy(bounds)
    }
}

class Lockables(private val config: LocksConfig, val custom: CustomLockables?) {
    // Resolved on first use, block and entity tags are not loaded while the config is decoded
    private val blockModes by lazy {
        config.lockableBlocks.byType("block") { id ->
            resolve(id, Tag.REGISTRY_BLOCKS, Material::class.java) { Material.matchMaterial(it.asString()) }
        }
    }

    private val entityModes by lazy {
        config.lockableEntities.byType("entity") { id ->
            resolve(id, Tag.REGISTRY_ENTITY_TYPES, EntityType::class.java, Registry.ENTITY_TYPE::get)
        }
    }

    fun claim(holder: LockHolder): CustomLockables.Claim? = when (holder) {
        is BlockLockHolder -> custom?.claim(holder.anchor)
        is EntityLockHolder -> custom?.claim(holder.entity)
    }

    fun isCustom(block: Block) = custom?.claim(block) != null

    fun isLockable(block: Block) = modeOf(block) != null
    fun isLockable(entity: Entity) = modeOf(entity) != null

    fun isPublicUse(lock: LockData, holder: LockHolder) = lock.publicUse ?: (modeOf(holder) == LockMode.BREAK_ONLY)

    /** Custom blocks get no toggles, their integrations handle storage themselves */
    fun togglesFor(holder: LockHolder): Set<LockToggle> = when (holder) {
        is BlockLockHolder -> if (isCustom(holder.primary)) emptySet() else togglesForType(holder.primary.type)
        is EntityLockHolder -> if (holder.entity is ItemFrame) setOf(LockToggle.COMPARATOR) else emptySet()
    }

    private fun modeOf(holder: LockHolder): LockMode? = when (holder) {
        is BlockLockHolder -> modeOf(holder.primary)
        is EntityLockHolder -> modeOf(holder.entity)
    }

    // A claim with no mode is a custom block or entity that is not lockable, so it must not fall back to its vanilla type
    private fun modeOf(block: Block): LockMode? {
        val claim = custom?.claim(block) ?: return blockModes[block.type]
        return claim.settings?.mode
    }

    private fun modeOf(entity: Entity): LockMode? {
        val claim = custom?.claim(entity) ?: return entityModes[entity.type]
        return claim.settings?.mode
    }

    private fun <T> Map<LockMode, List<String>>.byType(kind: String, resolve: (String) -> Collection<T>?): Map<T, LockMode> =
        entries.flatMap { (mode, ids) ->
            ids.flatMap { id ->
                resolve(id) ?: emptyList<T>().also { abyss.logger.w("Unknown lockable $kind $id in the locks config") }
            }.map { it to mode }
        }.toMap()

    private fun <T : Keyed> resolve(id: String, tagRegistry: String, type: Class<T>, single: (NamespacedKey) -> T?): Collection<T>? {
        val key = NamespacedKey.fromString(id.removePrefix("#").lowercase()) ?: return null

        return if (id.startsWith("#")) Bukkit.getTag(tagRegistry, key, type)?.values
        else single(key)?.let(::listOf)
    }
}

private val STORAGE = setOf(LockToggle.ITEM_INPUT, LockToggle.ITEM_OUTPUT, LockToggle.COMPARATOR)

private val SELF_FIRING_BLOCKS = setOf(Material.DROPPER, Material.DISPENSER, Material.CRAFTER)

private val STORAGE_BLOCKS = setOf(
    Material.CHEST, Material.TRAPPED_CHEST, Material.BARREL,
    Material.FURNACE, Material.SMOKER, Material.BLAST_FURNACE, Material.BREWING_STAND,
    Material.JUKEBOX, Material.CHISELED_BOOKSHELF,
)

internal fun togglesForType(type: Material): Set<LockToggle> = when {
    type in SELF_FIRING_BLOCKS || type == Material.HOPPER -> LockToggle.entries.toSet()
    type in STORAGE_BLOCKS
            || Tag.COPPER_CHESTS.isTagged(type)
            || Tag.SHULKER_BOXES.isTagged(type)
            || Tag.WOODEN_SHELVES.isTagged(type) -> STORAGE
    type == Material.DECORATED_POT -> setOf(LockToggle.ITEM_INPUT, LockToggle.COMPARATOR)
    type == Material.LECTERN || Tag.BEEHIVES.isTagged(type) -> setOf(LockToggle.COMPARATOR)
    else -> emptySet()
}
