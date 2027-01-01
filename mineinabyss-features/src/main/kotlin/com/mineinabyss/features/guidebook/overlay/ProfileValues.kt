package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideContent
import net.kyori.adventure.text.minimessage.MiniMessage

fun GuideContent.profileValues(shown: ProfileData, mutedTag: String): Map<String, String> {
    val discovered = discovered(shown.visitedLayers)
    val deepest = layers.layers.lastOrNull { it.id in discovered }
    val creatures = completion(shown.mobRecords)
    val guild = shown.guild?.run {
        mapOf(
            "guild_name" to escaped(name),
            "guild_level" to "$level",
            "guild_members" to "$members",
            "guild_capacity" to "$capacity",
            "guild_owner" to owner.orEmpty(),
        )
    }
    return guild.orEmpty() + mapOf(
        "name" to shown.player.name.orEmpty(),
        "coins" to "${shown.data?.orthCoinsHeld ?: 0}",
        "tokens" to "${shown.data?.mittyTokensHeld ?: 0}",
        "playtime" to "${shown.hoursPlayed}",
        "deaths" to "${shown.deaths}",
        "since_death" to "${shown.hoursAlive}",
        "deepest_layer" to (deepest?.colored ?: "$mutedTag${profile.noLayer}"),
        "creatures" to "${creatures.done}",
        "creatures_total" to "${creatures.total}",
        "creatures_percent" to "${creatures.percent}",
        "discord" to (shown.discord?.let(::escaped) ?: "$mutedTag${profile.noDiscord}"),
    )
}

private fun escaped(text: String) = MiniMessage.miniMessage().escapeTags(text)
