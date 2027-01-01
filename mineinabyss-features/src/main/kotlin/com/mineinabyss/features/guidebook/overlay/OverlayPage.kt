package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.overlay.Glide
import com.mineinabyss.features.overlay.PlaneElement
import net.kyori.adventure.key.Key

private const val SCROLL_TICKS = 4

enum class ProfileView { STATS, BACKGROUNDS, SETTINGS, HELP }

class BookState(var figureTurn: Float) {
    var profileView = ProfileView.STATS

    /** The background a second click buys */
    var confirmingBackground: String? = null
    var bestiaryLayer: String? = null
    val hiddenHostilities = mutableSetOf<String>()
    var galleryScroll = 0.0
    var expandedLayer: String? = null
    var selectedLocation: String? = null
    var selectedMob: String? = null
    var mobTurn = 0f
    var commandCategory: String? = null
    val scroll = Glide(SCROLL_TICKS)
    var maxScroll = 0.0

    /** Set by a page that scrolls by whole rows and has to be built again when it does, in page heights */
    var rowPitch: Double? = null
    val reveals = mutableListOf<Reveal>()

    fun limitScroll(max: Double) {
        maxScroll = max.coerceIn(0.0, GuideAssets.MAX_SCROLL)
        if (scroll.target > maxScroll) scroll.jumpTo(maxScroll)
    }

    fun viewKey() = listOf(bestiaryLayer, hiddenHostilities.sorted(), expandedLayer, selectedLocation, selectedMob, profileView, commandCategory).toString()

    fun clearSelection() {
        selectedMob = null
        selectedLocation = null
        profileView = ProfileView.STATS
    }
}

class Reveal(val layer: String, val band: Int, var progress: Double)

class OverlayPage(
    val id: String,
    val effect: (OverlayBook.Screen) -> Key? = { null },
    val selected: (BookState) -> Boolean = { false },
    val build: (OverlayBook.Screen) -> List<PlaneElement>,
)
