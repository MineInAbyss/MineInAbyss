package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.Tab

class OverlayPages(style: GuideStyle, images: GuideImages, content: GuideContent) {
    private val locations = LocationsPage(style, images, content)
    private val bestiary = BestiaryPage(style, images, content)
    private val gameplay = GameplayPage(style, images, content)
    private val profile = ProfilePage(style, images, content, gameplay::article)

    fun tab(tab: Tab): OverlayPage = when (tab) {
        Tab.PROFILE -> profile.page
        Tab.LOCATIONS -> locations.page
        Tab.BESTIARY -> bestiary.page
        Tab.GAMEPLAY -> gameplay.page
    }

    init {
        val used = content.bestiary.mobs.flatMap { listOfNotNull(it.image, it.card) } + content.gameplay.articles.mapNotNull { it.image } +
            content.locations.locations.mapNotNull { it.image }
        used.filter { it !in images.images }.distinct()
            .forEach { abyss.logger.w("Guidebook image $it has no $it.png in guidebook/textures") }
        style.animations.keys.filter { it !in images.images }
            .forEach { abyss.logger.w("Guidebook animation $it has no $it.png in guidebook/textures") }
    }
}
