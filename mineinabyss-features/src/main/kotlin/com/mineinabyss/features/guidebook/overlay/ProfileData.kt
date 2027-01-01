package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.components.PlayerData
import com.mineinabyss.components.guidebook.BestiaryRecords
import com.mineinabyss.components.guidebook.MobRecord
import com.mineinabyss.components.layer.VisitedLayers
import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.components.playerprofile.PlayerProfile
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.profile
import com.mineinabyss.features.guilds.extensions.GuildSummary
import com.mineinabyss.features.guilds.extensions.getGuildSummary
import com.mineinabyss.features.helpers.cachedLuckpermGroups
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.helpers.linkedDiscordAccount
import com.mineinabyss.features.helpers.luckpermGroups
import com.mineinabyss.features.helpers.mobRecords
import com.mineinabyss.features.helpers.visitedLayers
import com.mineinabyss.features.overlay.FigureLook
import com.mineinabyss.features.overlay.Figures
import com.mineinabyss.geary.papermc.datastore.decode
import com.mineinabyss.idofront.nms.nbt.getOfflinePDC
import io.papermc.paper.datacomponent.item.ResolvableProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bukkit.OfflinePlayer
import org.bukkit.Statistic
import org.bukkit.entity.Player

private const val TICKS_PER_HOUR = 20 * 60 * 60

/** @property layer Where the player is, or was when they left */
class ProfileData(
    val player: OfflinePlayer,
    val profile: PlayerProfile,
    val data: PlayerData?,
    val groups: List<String>,
    val guild: GuildSummary?,
    val visitedLayers: Set<String>,
    val mobRecords: Map<String, MobRecord>,
    val layer: String?,
    val look: FigureLook,
) {
    val hoursPlayed = hours(Statistic.PLAY_ONE_MINUTE)
    val hoursAlive = hours(Statistic.TIME_SINCE_DEATH)
    val deaths = player.getStatistic(Statistic.DEATHS)
    val discord = player.linkedDiscordAccount

    private fun hours(statistic: Statistic) = player.getStatistic(statistic) / TICKS_PER_HOUR
}

fun Player.profileData(guild: GuildSummary?, armor: Boolean = true) = ProfileData(
    player = this,
    profile = profile,
    data = playerDataOrNull,
    groups = cachedLuckpermGroups,
    guild = guild,
    visitedLayers = visitedLayers,
    mobRecords = mobRecords,
    layer = location.layer?.id,
    look = Figures.look(this, armor),
)

suspend fun OfflinePlayer.loadProfileData(): ProfileData {
    player?.let { return it.profileData(it.getGuildSummary(), armor = it.profile.showArmor) }

    // Worlds and sections belong to the main thread
    val layer = location?.layer?.id
    return withContext(Dispatchers.IO) { savedProfileData(layer) }
}

/** Reads from disk and LuckPerms, which can take seconds */
private fun OfflinePlayer.savedProfileData(layer: String?) = with(abyss.gearyGlobal) {
    val saved = getOfflinePDC()
    ProfileData(
        player = this@savedProfileData,
        profile = saved?.decode<PlayerProfile>() ?: PlayerProfile(),
        data = saved?.decode<PlayerData>(),
        groups = luckpermGroups,
        guild = getGuildSummary(),
        visitedLayers = saved?.decode<VisitedLayers>()?.layers.orEmpty(),
        mobRecords = saved?.decode<BestiaryRecords>()?.mobs.orEmpty(),
        layer = layer,
        look = FigureLook(ResolvableProfile.resolvableProfile().uuid(uniqueId).build()),
    )
}
