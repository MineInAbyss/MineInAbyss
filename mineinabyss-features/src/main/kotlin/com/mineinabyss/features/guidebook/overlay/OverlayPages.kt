package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideAction
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.Tab

class OverlayPages(style: GuideStyle, images: GuideImages, val content: GuideContent) {
    private val profile = ProfilePage(style, images, content)
    private val locations = LocationsPage(style, images, content)
    private val bestiary = BestiaryPage(style, images, content)
    private val gameplay = GameplayPage(style, images, content)

    fun tab(tab: Tab): OverlayPage = when (tab) {
        Tab.PROFILE -> profile.page
        Tab.LOCATIONS -> locations.page
        Tab.BESTIARY -> bestiary.page
        Tab.GAMEPLAY -> gameplay.page
    }

    fun byId(id: String): OverlayPage? = Tab.entries.firstOrNull { it.name.equals(id, ignoreCase = true) }?.let(::tab)
        ?: content.article(id)?.let(gameplay::article)
        ?: content.mob(id)?.let(bestiary::mob)

    init {
        val used = content.bestiary.mobs.flatMap { listOfNotNull(it.image, it.card) } + content.gameplay.articles.mapNotNull { it.image } +
            content.locations.locations.mapNotNull { it.image }
        used.filter { it !in images.images }.distinct()
            .forEach { abyss.logger.w("Guidebook image $it has no $it.png in guidebook/textures") }
        style.animations.keys.filter { it !in images.images }
            .forEach { abyss.logger.w("Guidebook animation $it has no $it.png in guidebook/textures") }
        val p = content.profile
        val buttons = p.identity.buttons + p.appearance.buttons + p.settings.links +
            content.bestiary.mobs.flatMap { it.buttons } + content.gameplay.articles.flatMap { it.buttons }
        (buttons.flatMap { it.actions } + p.settings.rows.flatMap { it.actions }).filterIsInstance<GuideAction.Open>().filter { byId(it.page) == null }
            .forEach { abyss.logger.w("Guidebook button opens unknown page ${it.page}") }
    }
}
