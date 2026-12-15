package com.mineinabyss.features.guidebook.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.LayerLocation
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.guilds.extensions.getGuildLevel
import com.mineinabyss.features.guilds.extensions.getGuildMemberCount
import com.mineinabyss.features.guilds.extensions.getGuildName
import com.mineinabyss.features.guilds.extensions.hasGuild
import com.mineinabyss.features.helpers.markRevealed
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.OverlayScreen
import com.mineinabyss.features.overlay.OverlaySession
import com.mineinabyss.features.overlay.Overlays
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.idofront.messaging.error
import com.mineinabyss.idofront.time.ticks
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import net.kyori.adventure.text.format.TextColor
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.entity.Player

class OverlayBook(private val style: GuideStyle, private val images: GuideImages, private val pages: OverlayPages) {
    private val waypoints = mutableMapOf<UUID, MutableMap<String, UUID>>()

    inner class Screen(override val player: Player) : OverlayScreen, PageContext {
        private val stack = ArrayDeque<OverlayPage>()
        override val state = BookState(style.input.figureTurn)
        override val guide get() = pages.content
        override val depth get() = stack.size + if (hasSelection()) 1 else 0
        override val layout get() = images.layout
        override val sounds get() = style.sounds.overlay
        override val pitchRange get() = style.input.pitchRange
        override val cursorScale get() = style.scales.cursor
        override val shaderCutoff = GuideAssets.SHADER_CUTOFF
        override val postEffect get() = stack.last().effect(state) ?: GuideAssets.page
        override val content get() = stack.last().id + state.viewKey()
        private val session get() = Overlays.session(player)?.takeIf { it.screen === this }
        private var reveals: Job? = null

        /** Every guild lookup is a database transaction, and each refresh builds the page twice */
        override val guild by lazy {
            player.takeIf { it.hasGuild() }?.let { GuildInfo(it.getGuildName().orEmpty(), it.getGuildLevel(), it.getGuildMemberCount()) }
        }

        override fun build(session: OverlaySession): List<PlaneElement> =
            (buildPage() + marker(0.0, "fixed") + marker(state.scroll, "moving")).also { playReveals() }

        private fun buildPage(): List<PlaneElement> {
            val page = stack.last()
            state.maxScroll = 0.0
            return runCatching { page.build(this) }.getOrElse { error ->
                abyss.logger.w("Guidebook page ${page.id} failed to build: $error")
                if (stack.size <= 1) throw error
                stack.removeLast()
                buildPage()
            }
        }

        override fun open(page: OverlayPage) {
            stack.addLast(page)
            state.scroll = 0.0
            val current = session ?: return Overlays.open(player, this)
            current.refresh()
            current.sound(style.sounds.page)
        }

        override fun openTab(page: OverlayPage) {
            if (stack.size == 1 && stack.last() === page && !hasSelection()) return
            stack.clear()
            state.clearSelection()
            open(page)
        }

        override fun openTab(tab: Tab) = openTab(pages.tab(tab))

        override fun openById(id: String) {
            pages.byId(id)?.let(::open) ?: player.error("No guidebook page called $id")
        }

        private fun hasSelection() = stack.last().selected(state)

        override fun back() {
            when {
                hasSelection() -> state.clearSelection()
                stack.size > 1 -> stack.removeLast()
                else -> return close()
            }
            state.scroll = 0.0
            refresh()
        }

        override fun close() {
            session?.close()
        }

        override fun refresh() {
            session?.refresh()
        }

        override fun runOutside(block: () -> Unit) {
            session?.runOutside(block)
        }

        override fun hasWaypoint(entry: LayerLocation) = entry.id in waypointsOf(player)

        override fun toggleWaypoint(entry: LayerLocation, center: Location?): Boolean {
            val marked = waypointsOf(player)
            val existing = marked.remove(entry.id)
            if (existing != null) {
                Waypoints.hide(player, existing)
                return true
            }
            if (center == null || center.world != player.world) return false
            val id = UUID.randomUUID()
            marked[entry.id] = id
            val color = TextColor.fromHexString(guide.layer(entry.layer).color)!!
            Waypoints.show(player, id, center, color.value())
            return true
        }

        override fun scroll(session: OverlaySession, notches: Int) {
            if (session.hovered is MannequinElement) return spin(session, notches * style.input.figureSpin)
            val next = (state.scroll + notches * style.input.scrollStep).coerceIn(0.0, state.maxScroll)
            if (next == state.scroll) return
            state.scroll = next
            session.refresh()
        }

        override fun holdsCursor(session: OverlaySession): Boolean {
            state.figureGrabbed = state.figureGrabbed && figures(session).isNotEmpty()
            return state.figureGrabbed
        }

        override fun drag(session: OverlaySession, yaw: Float, pitch: Float) = spin(session, yaw * style.input.figureDrag)

        private val OverlaySession.allElements get() = elements + mirror

        private fun figures(session: OverlaySession) = session.allElements.filterIsInstance<MannequinElement>()

        private fun spin(session: OverlaySession, degrees: Float) {
            state.figureTurn += degrees
            figures(session).forEach { it.rotate(degrees) }
        }

        private fun playReveals() {
            if (state.reveals.isEmpty() || reveals != null) return
            reveals = abyss.launch {
                while (state.reveals.isNotEmpty()) {
                    delay(1.ticks)
                    val session = session?.takeIf { it.allElements.any { element -> element is MapSignal } } ?: break
                    tickReveals(session)
                }
                reveals = null
            }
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
        private fun marker(scroll: Double, which: String): OverlayElement {
            val emote = GuideAssets.marker
            val w = GuideAssets.markerWidth(layout)
            val h = GuideAssets.markerHeight(layout)
            return OverlayElement(
                GuideAssets.MARKER_X - scroll * GuideAssets.MARKER_RATE - w / 2, GuideAssets.MARKER_Y - h / 2, w, h,
                Emotes.component(emote), GuideAssets.MARKER_SCALE,
                glyphHeight = emote.height,
                ascent = emote.ascent,
                depth = GuideAssets.MARKER_DISTANCE,
                id = "marker:$which",
            )
        }
    }

    private fun waypointsOf(player: Player) = waypoints.getOrPut(player.uniqueId) { mutableMapOf() }

    fun open(player: Player, page: OverlayPage = pages.tab(Tab.PROFILE)) {
        (Overlays.session(player)?.screen as? Screen)?.openTab(page) ?: Screen(player).open(page)
    }

    fun close(player: Player) = Overlays.session(player)?.takeIf { it.screen is Screen }?.close()

    fun closeAll() {
        Overlays.closeAll { it is Screen }
        Bukkit.getOnlinePlayers().forEach(::clearWaypoints)
    }

    fun clearWaypoints(player: Player) = waypoints.remove(player.uniqueId)?.values?.forEach { Waypoints.hide(player, it) }
}
