package com.mineinabyss.features.advancements.map

import com.mineinabyss.features.advancements.Advancement
import com.mineinabyss.features.advancements.AdvancementManager
import com.mineinabyss.features.advancements.AdvancementsConfig
import com.mineinabyss.features.advancements.NodeState
import com.mineinabyss.features.guidebook.overlay.GuideAssets
import com.mineinabyss.features.overlay.Glide
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.OverlayScreen
import com.mineinabyss.features.overlay.OverlaySession
import com.mineinabyss.features.overlay.OverlaySounds
import com.mineinabyss.features.overlay.Overlays
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.idofront.messaging.error
import com.mineinabyss.idofront.textcomponents.miniMsg
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import org.bukkit.entity.Player

private val POST_EFFECT = Key.key("mineinabyss", "overlay/advancements")
private val SOUNDS = OverlaySounds(hover = Sound.sound(Key.key("ui.button.click"), Sound.Source.MASTER, 0.3f, 2f))

private const val END_MARGIN = 0.08
private const val BUTTON_X = -0.1
private const val BUTTON_SPACING = 0.09

private const val TOOLTIP_PIXELS = 150

private const val NOTCH = 0.11
private const val NOTCH_TICKS = 4

/** How far outside the window elements are spawned already, so they are there before they scroll in */
private const val SPAWN_MARGIN = 0.15

class AdvancementMapMenu(
    private val config: AdvancementMapConfig,
    private val advancements: AdvancementsConfig,
    private val manager: AdvancementManager,
) {
    val pages get() = config.pages.keys

    fun open(player: Player, page: String? = pages.firstOrNull(), unlockOnClick: Boolean = false) {
        if (page == null) return player.error("The advancement map has no pages")
        Overlays.open(player, Screen(player, page, unlockOnClick))
    }

    internal inner class Screen(private val player: Player, private var pageId: String, private val unlockOnClick: Boolean) : OverlayScreen {
        private val page get() = config.pages.getValue(pageId)
        private var states = emptyMap<String, NodeState>()
        private lateinit var reveal: PageReveal
        private var laidOutPage: String? = null
        private var main = emptyList<PlaneElement>()
        private var mirror = emptyList<PlaneElement>()
        private val scroll = Glide(NOTCH_TICKS)
        private var maxScroll = 0.0

        override val postEffect = POST_EFFECT
        override val layout = LAYOUT
        override val sounds = SOUNDS
        override val shaderCutoff = GuideAssets.SHADER_CUTOFF
        override val content get() = pageId

        override fun build(session: OverlaySession): List<PlaneElement> {
            val current = currentStates()
            if (current != states || pageId != laidOutPage) {
                states = current
                laidOutPage = pageId
                layOut(session)
            }
            return elementsOf(main)
        }

        override fun buildMirror(session: OverlaySession) = elementsOf(mirror)

        private fun elementsOf(drawn: List<PlaneElement>): List<PlaneElement> {
            // Elements are where the glide shows them by now, the ones it is about to reach have to be there as well
            val ahead = scroll.target - scroll.current
            val top = WINDOW.y - SPAWN_MARGIN + minOf(ahead, 0.0)
            val bottom = WINDOW.y + WINDOW.h + SPAWN_MARGIN + maxOf(ahead, 0.0)
            val near = drawn.filter { it.bottom > top && it.y < bottom }
            return near + listOfNotNull(scrollBar(scroll.target, maxScroll), fitMarker())
        }

        private fun currentStates() = page.nodes.keys.associateWith { manager.stateOf(player, it) }

        override fun tick(session: OverlaySession) {
            if (currentStates() != states) session.refresh()
        }

        override fun scroll(session: OverlaySession, notches: Int) {
            val target = (scroll.target + notches * NOTCH).coerceIn(0.0, maxScroll)
            if (target == scroll.target) return
            scroll.glideTo(target)
            (main + mirror).forEach(PlaneElement::onGlide)
            session.refresh()
        }

        private fun layOut(session: OverlaySession) {
            reveal = PageReveal(page, manager::requiresOf, states::getValue)
            val end = reveal.limit ?: ((page.nodes.values.maxOfOrNull { it.y } ?: 0.0) + END_MARGIN)
            maxScroll = (end - WINDOW.y - WINDOW.h).coerceAtLeast(0.0)
            if (scroll.target > maxScroll) scroll.jumpTo(maxScroll)
            main = draw(session)
            mirror = draw(session)
        }

        private fun isConcealed(id: String) = !unlockOnClick && id in reveal.concealed

        private fun draw(session: OverlaySession): List<PlaneElement> {
            val map = depthMarks(pageId, page) + lines(pageId, page, reveal.shown, states) + reveal.shown.flatMap { node(session, it) }
            val buttons = if (pages.size > 1) pageButtons(session) else emptyList()
            return map.onEach { it.follow(scroll, WINDOW) } + buttons
        }

        private fun node(session: OverlaySession, id: String): List<PlaneElement> {
            val node = page.nodes.getValue(id)
            val advancement = advancements.byId(id) ?: return emptyList()
            val state = states.getValue(id)
            val toggle = {
                if (state == NodeState.COMPLETED) manager.revoke(player, advancement) else manager.complete(player, advancement)
                session.refresh()
            }
            return NodeSprite(
                id, node.at, node.item, node.frame, state,
                concealed = isConcealed(id),
                tooltip = { tooltipText(advancement).flatMap { MinecraftFont.wrap(it, TOOLTIP_PIXELS) }.map { it.miniMsg() } },
                onClick = toggle.takeIf { unlockOnClick },
            ).elements
        }

        private fun pageButtons(session: OverlaySession) = config.pages.entries.flatMapIndexed { i, (id, page) ->
            val at = Point(BUTTON_X, 0.5 + (i - (pages.size - 1) / 2.0) * BUTTON_SPACING)
            val state = if (id == pageId) NodeState.COMPLETED else NodeState.IN_PROGRESS
            NodeSprite("page:$id", at, page.icon, NodeFrame.BASE, state, tooltip = { listOf(page.title.miniMsg()) }) {
                pageId = id
                scroll.jumpTo(0.0)
                session.refresh()
            }.elements
        }

        private fun tooltipText(advancement: Advancement): List<String> {
            if (isConcealed(advancement.id)) return listOf("???", waitingText(advancement))

            val state = states.getValue(advancement.id)
            val counted = if (state == NodeState.COMPLETED) emptyList() else advancement.conditions.withIndex().filter { it.value.target > 1 }
            val counts = counted.map { (i, condition) ->
                val count = condition.tally(manager.progressOf(player, advancement, i))
                if (advancement.conditions.size == 1) count else "${condition.label} $count"
            }
            val description = advancement.description.lines().filter(String::isNotBlank).map { "<gray>$it" }
            return listOf(advancement.name) + description + stateText(state) + counts
        }

        private fun waitingText(advancement: Advancement): String {
            val names = advancement.requires.filter { it in reveal.shown && !isConcealed(it) && states[it] != NodeState.COMPLETED }.mapNotNull { advancements.byId(it)?.name }
            if (names.isEmpty()) return stateText(NodeState.LOCKED)

            val list = listOf(names.dropLast(1).joinToString(), names.last()).filter(String::isNotEmpty).joinToString(" and ")
            return "<red>Complete $list first"
        }

        private fun stateText(state: NodeState) = when (state) {
            NodeState.LOCKED -> "<red>Locked"
            NodeState.IN_PROGRESS -> "<yellow>In progress"
            NodeState.COMPLETED -> "<green>Completed"
        }
    }
}
