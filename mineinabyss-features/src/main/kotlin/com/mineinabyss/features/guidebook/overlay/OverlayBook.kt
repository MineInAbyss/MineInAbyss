package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.LayerLocation
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.guidebook.profile
import com.mineinabyss.features.guilds.extensions.getGuildSummary
import com.mineinabyss.features.helpers.markRevealed
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.OverlayScreen
import com.mineinabyss.features.overlay.OverlaySession
import com.mineinabyss.features.overlay.Overlays
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.emoteElement
import com.mineinabyss.idofront.messaging.error
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.OfflinePlayer
import org.bukkit.entity.Player

class OverlayBook(private val style: GuideStyle, private val images: GuideImages, private val pages: OverlayPages, private val content: GuideContent) {
    private val waypoints = Waypoints()

    /** @param visited Whose profile is shown, null in the player's own book */
    inner class Screen(val player: Player, private val visited: ProfileData? = null) : OverlayScreen {
        private val stack = ArrayDeque<OverlayPage>()
        val state = BookState(style.input.figureTurn)
        private var figureGrabbed = false
        private var settling = false
        val messages get() = this@OverlayBook.content.profile.messages
        val own get() = visited == null
        val tabs get() = if (own) Tab.entries else listOf(Tab.PROFILE)
        val nested get() = stack.size > 1 || hasSelection()
        override val layout get() = images.layout
        override val sounds get() = style.sounds.overlay
        override val shaderCutoff = GuideAssets.SHADER_CUTOFF
        override val reserved = GuideAssets.scrollMarkers(images.layout)
        override val postEffect get() = stack.last().effect(this) ?: GuideAssets.page
        override val content get() = stack.last().id + state.viewKey()
        private val session get() = Overlays.session(player)?.takeIf { it.screen === this }

        /** Every guild lookup is a database transaction, and each refresh builds the page twice */
        private val guild by lazy { player.getGuildSummary() }
        val shownProfile get() = visited?.profile ?: player.profile
        fun shownData() = visited ?: player.profileData(guild)

        override fun build(session: OverlaySession): List<PlaneElement> =
            buildPage() + marker("fixed") + marker("moving").slide(state.scroll, dx = -GuideAssets.MARKER_RATE, dy = 0.0)

        private fun buildPage(): List<PlaneElement> {
            val page = stack.last()
            state.maxScroll = 0.0
            state.rowPitch = null
            return runCatching { page.build(this) }.getOrElse { error ->
                abyss.logger.w("Guidebook page ${page.id} failed to build: $error")
                if (stack.size <= 1) throw error
                stack.removeLast()
                buildPage()
            }
        }

        fun open(page: OverlayPage) {
            stack.addLast(page)
            state.scroll.jumpTo(0.0)
            val current = session ?: return Overlays.open(player, this)
            current.refresh()
            current.sound(style.sounds.page)
        }

        fun openTab(tab: Tab) {
            val page = pages.tab(tab)
            if (stack.size == 1 && stack.last() === page && !hasSelection()) return
            stack.clear()
            state.clearSelection()
            open(page)
        }

        private fun hasSelection() = stack.last().selected(state)

        fun back() {
            val scroll = if (state.selectedMob != null) state.galleryScroll else 0.0
            when {
                hasSelection() -> state.clearSelection()
                stack.size > 1 -> stack.removeLast()
                else -> return close()
            }
            state.scroll.jumpTo(scroll)
            refresh()
        }

        fun close() {
            session?.close()
        }

        fun refresh() {
            session?.refresh()
        }

        fun navigate(change: BookState.() -> Unit) {
            state.change()
            state.scroll.jumpTo(0.0)
            refresh()
        }

        fun runOutside(block: () -> Unit) {
            session?.runOutside(block)
        }

        fun withName(text: String) = text.replace("{player}", player.name)

        fun isMarked(entry: LayerLocation) = waypoints.isMarked(player, entry.id)

        fun toggleMark(entry: LayerLocation, center: Location?): Boolean {
            val color = TextColor.fromHexString(this@OverlayBook.content.layer(entry.layer).color)!!
            return waypoints.toggle(player, entry.id, center, color.value())
        }

        override fun tick(session: OverlaySession) {
            if (settling && state.scroll.remaining == 0) {
                settling = false
                session.refresh()
            }
            if (state.reveals.isNotEmpty()) tickReveals(session)
        }

        override fun scroll(session: OverlaySession, notches: Int) {
            if (session.hovered is TurnableElement) return spin(session, notches * style.input.figureSpin)
            val step = state.rowPitch ?: style.input.scrollStep
            val next = (state.scroll.target + notches * step).coerceIn(0.0, state.maxScroll)
            if (next == state.scroll.target) return
            state.scroll.glideTo(next)
            session.allElements.forEach(PlaneElement::onGlide)
            if (state.rowPitch == null) return
            settling = true
            session.refresh()
        }

        override fun holdsCursor(session: OverlaySession): Boolean {
            figureGrabbed = figureGrabbed && figures(session).isNotEmpty()
            return figureGrabbed
        }

        override fun drag(session: OverlaySession, yaw: Float, pitch: Float) = spin(session, yaw * style.input.figureDrag)

        fun toggleGrab() {
            figureGrabbed = !figureGrabbed
            refresh()
        }

        private val OverlaySession.allElements get() = elements + mirror

        private fun figures(session: OverlaySession) = session.allElements.filterIsInstance<TurnableElement>()

        private fun spin(session: OverlaySession, degrees: Float) {
            if (state.selectedMob != null) state.mobTurn += degrees else state.figureTurn += degrees
            figures(session).forEach { it.rotate(degrees) }
        }

        private fun tickReveals(session: OverlaySession) {
            val signals = session.allElements.filterIsInstance<FogSignal>()
            if (signals.none { signal -> state.reveals.any { it.band == signal.band } }) return
            state.reveals.forEach { reveal ->
                reveal.progress += 1.0 / style.reveal.durationTicks
                signals.filter { it.band == reveal.band }.forEach { it.set(reveal.progress) }
            }
            val done = state.reveals.filter { it.progress >= 1.0 }.ifEmpty { return }
            done.forEach { player.markRevealed(it.layer) }
            state.reveals.removeAll(done)
            session.refresh()
        }

        /** The shaders read the scroll from the distance between the fixed and moving marker */
        private fun marker(which: String): OverlayElement = layout.emoteElement(
            GuideAssets.marker, GuideAssets.MARKER_SCALE,
            GuideAssets.MARKER_X, GuideAssets.MARKER_Y, anchorX = 0.5, anchorY = 0.5,
            depth = GuideAssets.MARKER_DISTANCE,
            id = "marker:$which",
        )
    }

    fun open(player: Player) {
        val screen = (Overlays.session(player)?.screen as? Screen)?.takeIf { it.own } ?: Screen(player)
        screen.openTab(Tab.PROFILE)
    }

    suspend fun openProfile(player: Player, owner: OfflinePlayer) {
        if (owner.uniqueId == player.uniqueId) return open(player)
        if (!owner.isOnline && !owner.hasPlayedBefore()) return player.error(content.profile.messages.unknownPlayer)

        val data = owner.loadProfileData()
        if (player.isOnline) Screen(player, data).openTab(Tab.PROFILE)
    }

    fun close(player: Player) = Overlays.session(player)?.takeIf { it.screen is Screen }?.close()

    fun closeAll() {
        Overlays.closeAll { it is Screen }
        Bukkit.getOnlinePlayers().forEach(::clearMarks)
    }

    fun clearMarks(player: Player) = waypoints.clear(player)

    fun enterSection(player: Player, section: String?) = waypoints.enterSection(player, section)
}
