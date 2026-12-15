package com.mineinabyss.features

import com.charleskorn.kaml.YamlComment
import com.mineinabyss.features.core.CoreFeatureConfig
import com.mineinabyss.features.cosmetics.CosmeticsConfig
import com.mineinabyss.features.keepinventory.KeepInvConfig
import com.mineinabyss.features.locks.LocksConfig
import com.mineinabyss.features.misc.MiscConfig
import com.mineinabyss.features.mobhealth.MobHealthConfig
import com.mineinabyss.features.orthbanking.OrthBankConfig
import com.mineinabyss.features.patreons.PatreonConfig
import com.mineinabyss.features.playerprofile.PlayerProfileConfig
import kotlinx.serialization.Serializable

@Serializable
class Toggle(var enabled: Boolean = false)

/**
 * Root config for MineInAbyss, defines which features are enabled (each feature checks this via a `require` block when it starts.)
 *
 * Some smaller features put their config directly in here, while larger ones use separate files or multiple sets of files as needed.
 */
@Serializable
class AbyssFeatureConfig(
    @YamlComment("Ignore following options, enable all features")
    val enableAll: Boolean = false, //TODO reimplement
    val ansiblePull: Toggle = Toggle(),
    val achievements: Toggle = Toggle(),
    @YamlComment("Choose which features to enable with true/false")
    val antiCheese: Toggle = Toggle(),
    val cinematics: Toggle = Toggle(),
    val core: CoreFeatureConfig = CoreFeatureConfig(),
    val cosmetics: CosmeticsConfig = CosmeticsConfig(),
    val curse: Toggle = Toggle(),
    val customHud: Toggle = Toggle(),
    val descent: Toggle = Toggle(),
    val dialogs: Toggle = Toggle(),
    val guilds: Toggle = Toggle(),
    val hubstorage: Toggle = Toggle(),
    val keepInventory: KeepInvConfig = KeepInvConfig(),
    val layers: Toggle = Toggle(),
    val locationPoints: Toggle = Toggle(),
    val locks: LocksConfig = LocksConfig(),
    val menuButtons: Toggle = Toggle(),
    val lootCrates: Toggle = Toggle(),
    val mobHealth: MobHealthConfig = MobHealthConfig(),
    val misc: MiscConfig = MiscConfig(),
    val music: Toggle = Toggle(),
    val npcs: Toggle = Toggle(),
    val shopkeeping: Toggle = Toggle(),
    val okiboTravel: Toggle = Toggle(),
    val orthBanking: OrthBankConfig = OrthBankConfig(),
    val patreon: PatreonConfig = PatreonConfig(),
    val playerProfile: PlayerProfileConfig = PlayerProfileConfig(),
    val pvp: Toggle = Toggle(),
    val regionContexts: Toggle = Toggle(),
    val relics: Toggle = Toggle(),
    val tools: Toggle = Toggle(),
    val transitions: Toggle = Toggle(),
    val triggerPoints: Toggle = Toggle(),
    val tutorial: Toggle = Toggle(),
    val quests: Toggle = Toggle(),
    val goals: Toggle = Toggle(),
    val respawn: Toggle = Toggle(),
    val whistle: Toggle = Toggle(),
    val guidebook: Toggle = Toggle(),
) {
}
