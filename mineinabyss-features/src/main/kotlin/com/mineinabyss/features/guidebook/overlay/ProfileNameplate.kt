package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.emojy.config.Emote
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.emoteElement
import com.mineinabyss.idofront.textcomponents.miniMsg

private val STAFF_RANKS = listOf(
    "admin", "seniordeveloper", "communitymanager", "seniorbuilder", "seniordesigner", "moderator", "developer",
    "buildlead", "builder", "designer", "helper", "juniordeveloper", "juniorbuilder", "juniordesigner",
)

class ProfileNameplate(style: GuideStyle, images: GuideImages, content: GuideContent) : ProfileWidgets(style, images, content) {
    /** The name is centred above the figure, a long one moves aside for the rank and then shrinks */
    fun build(shown: ProfileData): List<PlaneElement> {
        val name = shown.player.name.orEmpty()
        val plate = p.nameplate.box
        val gap = l.mapIcons.gap
        val paper = Emotes.get(GuideAssets.NAMEPLATE)
        val middle = plate.y + plate.h * Emotes.bounds(paper).run { top + bottom } / 2 / paper.height
        val rank = rank(shown.groups, plate.x + plate.w - p.nameplatePadding, middle)
        val whistle = shown.layer?.let { content.layer(it).whistle }?.let(Emotes::find)
        val whistleW = whistle?.let { layout.textWidth(Emotes.width(it), scaleOf(it, p.whistleSize)) + gap } ?: 0.0

        val left = plate.x + p.nameplatePadding + whistleW
        val right = rank.x - gap
        val text = fitted("$title$name", right - left, s.name)
        val nameW = text.width
        val nameX = (p.figure.x + (p.figure.w - nameW) / 2).coerceAtMost(right - nameW).coerceAtLeast(left)
        val icon = whistle?.let { layout.emoteElement(it, scaleOf(it, p.whistleSize), nameX - whistleW, middle, anchorY = 0.5) }
        return listOfNotNull(artwork(paper, plate, GuideAssets.CONTENT_BACK_DISTANCE), rank, icon) +
            column(nameX, middle - lineHeight(text.scale) / 2, nameW, text)
    }

    private fun rank(groups: List<String>, right: Double, middle: Double): PlaneElement {
        val roles = roles(groups)
        val top = roles.firstOrNull() ?: return noRank(right, middle)
        val others = roles.drop(1)
        return layout.emoteElement(
            top, scaleOf(top, p.rankSize), right, middle, anchorX = 1.0, anchorY = 0.5,
            tooltip = { others.map { ":${it.id}:".miniMsg() } }.takeIf { others.isNotEmpty() },
        )
    }

    private fun noRank(right: Double, middle: Double): PlaneElement {
        val text = small("$muted${content.profile.noRank}")
        return column(right - text.width, middle - lineHeight(text.scale) / 2, text.width, text).single()
    }

    /** From the highest staff rank down to the supporter tier */
    private fun roles(groups: List<String>): List<Emote> {
        val staff = STAFF_RANKS.filter { it in groups }
        val supporter = groups.firstOrNull { "patreon" in it || "supporter" in it }
        return (staff + listOfNotNull(supporter)).mapNotNull { Emotes.find("player_profile_rank_$it") }
    }
}
