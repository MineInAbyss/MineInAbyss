package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.LayerLocation
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.overlay.PlaneElement
import net.kyori.adventure.key.Key
import org.bukkit.Location
import org.bukkit.entity.Player

interface PageContext {
    val player: Player
    val state: BookState
    val guide: GuideContent
    fun open(page: OverlayPage)
    fun openTab(page: OverlayPage)
    fun openTab(tab: Tab)
    fun openById(id: String)
    fun back()
    fun close()
    fun refresh()
    /** Closes the book and runs the block on the next tick */
    fun runOutside(block: () -> Unit)
    /** False when the location has no resolvable centre */
    fun toggleWaypoint(entry: LayerLocation, center: Location?): Boolean
    fun hasWaypoint(entry: LayerLocation): Boolean
    val depth: Int
    val guild: GuildInfo?
}

class GuildInfo(val name: String, val level: Int, val members: Int)

fun PageContext.navigate(change: BookState.() -> Unit) {
    state.change()
    state.scroll = 0.0
    refresh()
}

class BookState(var figureTurn: Float) {
    var bestiaryLayer: String? = null
    val hiddenHostilities = mutableSetOf<String>()
    var mobPage = 0
    var expandedLayer: String? = null
    var selectedLocation: String? = null
    var selectedMob: String? = null
    var commandCategory: String? = null
    var scroll = 0.0
    var maxScroll = 0.0
    var figureGrabbed = false
    val reveals = mutableListOf<Reveal>()

    fun viewKey() = listOf(bestiaryLayer, hiddenHostilities.sorted(), mobPage, expandedLayer, selectedLocation, selectedMob, commandCategory).toString()

    fun clearSelection() {
        selectedMob = null
        selectedLocation = null
    }
}

class Reveal(val layer: String, val band: Int, var progress: Double)

class OverlayPage(
    val id: String,
    val effect: (BookState) -> Key? = { null },
    val selected: (BookState) -> Boolean = { false },
    val build: (PageContext) -> List<PlaneElement>,
)
