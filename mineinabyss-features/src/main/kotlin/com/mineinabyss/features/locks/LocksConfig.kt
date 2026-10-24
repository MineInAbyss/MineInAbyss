package com.mineinabyss.features.locks

import com.charleskorn.kaml.YamlComment
import com.mineinabyss.components.locks.LockMode
import com.mineinabyss.geary.prefabs.PrefabKey
import kotlinx.serialization.Serializable

@Serializable
class LocksConfig(
    val enabled: Boolean = false,
    val lockItem: PrefabKey = PrefabKey.of("mineinabyss", "lock"),
    val lockableBlocks: Map<LockMode, List<String>> = mapOf(
        LockMode.ACCESS to listOf(
            "chest", "trapped_chest", "#minecraft:copper_chests", "barrel", "#minecraft:shulker_boxes",
            "furnace", "blast_furnace", "smoker", "hopper", "dropper", "dispenser", "crafter", "brewing_stand",
            "lectern", "chiseled_bookshelf", "#minecraft:wooden_shelves", "decorated_pot", "player_head", "player_wall_head",
            "jukebox", "#minecraft:campfires", "#minecraft:beehives", "beacon", "daylight_detector", "calibrated_sculk_sensor",
            "repeater", "comparator", "lever", "#minecraft:buttons", "note_block",
        ),
        LockMode.BREAK_ONLY to listOf(
            "#minecraft:anvil", "grindstone", "stonecutter", "loom", "smithing_table", "cartography_table",
            "ender_chest", "enchanting_table", "redstone_wire", "redstone_torch", "redstone_wall_torch", "redstone_block",
            "observer", "piston", "sticky_piston", "target", "tripwire_hook", "redstone_lamp", "#minecraft:pressure_plates",
        ),
    ),
    val lockableEntities: Map<LockMode, List<String>> = mapOf(
        LockMode.ACCESS to listOf("armor_stand", "item_frame", "glow_item_frame"),
        LockMode.BREAK_ONLY to listOf("painting"),
    ),
    val selectLimit: Int = 128,
    @YamlComment("How many connected locked redstone wires share one padlock")
    val wireGroupSize: Int = 8,
    val display: LockDisplayConfig = LockDisplayConfig(),
)

@Serializable
class LockDisplayConfig(
    val padlock: PadlockDisplayConfig = PadlockDisplayConfig(),
    val hitbox: HitboxConfig = HitboxConfig(),
    val outline: OutlineConfig = OutlineConfig(),
    val info: InfoDisplayConfig = InfoDisplayConfig(),
)

@Serializable
class PadlockDisplayConfig(
    val scale: Float = 0.5f,
)

@Serializable
class HitboxConfig(
    val range: Double = 6.0,
    val sizePerScale: Float = 0.7f,
)

@Serializable
class OutlineConfig(
    val range: Double = 16.0,
    val max: Int = 256,
)

@Serializable
class InfoDisplayConfig(
    val range: Double = 5.0,
)
