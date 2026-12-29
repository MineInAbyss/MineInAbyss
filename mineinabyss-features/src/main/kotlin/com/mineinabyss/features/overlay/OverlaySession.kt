package com.mineinabyss.features.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.github.shynixn.mccoroutine.bukkit.ticks
import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.freeze
import com.mineinabyss.features.helpers.hideArmor
import com.mineinabyss.features.helpers.hideSelf
import com.mineinabyss.features.helpers.viewThrough
import com.mineinabyss.idofront.nms.aliases.toNMS
import kotlinx.coroutines.delay
import net.kyori.adventure.key.Key
import net.minecraft.network.protocol.common.ClientboundPostEffectsPacket
import net.minecraft.resources.Identifier
import org.bukkit.Fluid
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.TileState
import org.bukkit.block.data.BlockData
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player

private val AIR = Material.AIR.createBlockData()
private val WATER = Material.WATER.createBlockData()

/** Attack, interact and arm swing all arrive for one click */
private const val CLICK_DEBOUNCE_MILLIS = 150

private const val CLEAR_INTERVAL_TICKS = 2

/** @property mirror F5 cannot be canceled, so the front view gets its own copy of the page behind the player */
class OverlaySession(
    val player: Player,
    var screen: OverlayScreen,
    val camera: ArmorStand,
    val view: PlaneView,
    private val mirrorView: PlaneView,
    val origin: Location,
    private val cleared: List<Block>,
    val fallDistance: Float,
) {
    internal val nearby = NearbyEntities(player, camera, view, mirrorView)
    internal val cursor = OverlayCursor(player, view, onMove = ::onMouseMove, onEscape = { abyss.launch { if (isOpen()) close() } })
    var elements: List<PlaneElement> = emptyList()
        private set
    var mirror: List<PlaneElement> = emptyList()
        private set
    var hovered: PlaneElement? = null
        private set
    var shown = false
        private set
    private var tooltip: List<PlaneElement> = emptyList()
    private var mirrorTooltip: List<PlaneElement> = emptyList()
    private var shownAnchor: Box? = null

    /** Read on the netty thread */
    @Volatile internal var shownEffect: Identifier? = null
        private set

    private val lingering = mutableListOf<PlaneElement>()
    private var shownContent: Any? = null
    private var lastClick = 0L
    private val fakes = cleared.associateWith(::emptied).toMutableMap()

    fun close() = Overlays.close(player)

    fun sound(key: Key?) = screen.sounds.play(player, key)

    fun runOutside(block: () -> Unit) {
        close()
        abyss.launch {
            delay(1.ticks)
            if (player.isOnline) block()
        }
    }

    /**
     * The client only reports rotation while riding, and the server only accepts it from a rider of the camera.
     * Mounting after the switch keeps the view from ever rendering at rider height
     */
    fun show() {
        clearView()
        player.viewThrough(camera)
        player.hideArmor()
        player.hideSelf()
        // A frozen player's own camera zooms in from the zero movement speed, the stand's camera does not
        player.freeze(Overlays.heldKey)
        camera.addPassenger(player)
        cursor.mount()
        shown = true
        refresh()
        abyss.launch {
            var ticks = 0
            while (true) {
                delay(1.ticks)
                if (!isOpen()) break

                if (++ticks % CLEAR_INTERVAL_TICKS == 0) clearView()
                tick()
            }
        }
    }

    private fun tick() {
        runCatching { screen.tick(this) }.onFailure { error ->
            abyss.logger.w("Overlay ${screen.postEffect} failed to tick: $error")
            close()
        }
        if (!isOpen()) return

        // Elements can move under a resting cursor
        if (!cursor.held) hoverOver(target())
        if (tooltipAnchor() != shownAnchor) showTooltip()
    }

    private fun clearView() {
        if (screen.hidesNearby) nearby.hideWithin(screen.shaderCutoff)
        // A block update from the server would have brought the real block back
        fakes.forEach { (block, data) -> player.sendBlockChange(block.location, data) }
    }

    /** Cleared blocks without water are air for this player, so they can hold a fake block like real air */
    fun canFake(block: Block) = block.type.isAir || block in cleared && emptied(block) == AIR

    /** Air in place of a waterlogged block would leave a hole in the water, with its walls drawn over the page */
    private fun emptied(block: Block) = if (block.world.getFluidData(block.location).fluidType == Fluid.EMPTY) AIR else WATER

    fun fake(block: Block, data: BlockData) {
        fakes[block] = data
        player.sendBlockChange(block.location, data)
    }

    fun unfake(block: Block) {
        if (block in cleared) return fake(block, emptied(block))
        fakes.remove(block)
        player.sendBlockChange(block.location, block.blockData)
    }

    fun restoreBlocks() {
        fakes.keys.forEach { block ->
            player.sendBlockChange(block.location, block.blockData)
            (block.state as? TileState)?.let { player.sendBlockUpdate(block.location, it) }
        }
        fakes.clear()
    }

    fun refresh() {
        if (!shown) return
        val built = runCatching { screen.build(this) }.getOrElse { error ->
            abyss.logger.w("Overlay ${screen.postEffect} failed to build: $error")
            close()
            return
        }
        val mirrored = runCatching { screen.buildMirror(this) }
            .onFailure { abyss.logger.w("Overlay ${screen.postEffect} mirror failed to build: $it") }
            .getOrDefault(emptyList())
        applyEffect()
        val leftovers = place(elements, built, view) + place(mirror, mirrored, mirrorView)
        elements = built
        mirror = mirrored
        val content = screen.content
        if (content != null && content == shownContent) removeLater(leftovers) else leftovers.forEach(PlaneElement::remove)
        shownContent = content
        cursor.hold(screen.holdsCursor(this))
        setHovered(target())
        showTooltip()
    }

    /** [removeElements] takes whatever is still lingering, since a plugin disable cancels the delayed removal */
    private fun removeLater(leftovers: List<PlaneElement>) {
        lingering += leftovers
        abyss.launch {
            delay(2.ticks)
            lingering -= leftovers.toSet()
            // A screen may have returned an element it held on to again
            (leftovers - elements.toSet() - mirror.toSet()).forEach(PlaneElement::remove)
        }
    }

    fun removeElements() = (elements + mirror + lingering + tooltip + mirrorTooltip).forEach(PlaneElement::remove)

    private fun place(old: List<PlaneElement>, new: List<PlaneElement>, view: PlaneView) = old.toMutableList().also { spare ->
        new.forEach { element ->
            // It still has its display, which adopting from itself would drop and spawning again would orphan
            if (spare.remove(element) || lingering.remove(element)) return@forEach
            spare.firstOrNull { it.key == element.key && element.adopt(it, view) }?.let(spare::remove) ?: element.spawn(player, view)
        }
    }

    private fun target() = elements
        .filter { (it.clickable || it.tooltip != null) && it.contains(cursor.x, cursor.y) }
        .minWithOrNull(compareBy({ it.backdrop }, { it.hitBox.distanceSq(cursor.x, cursor.y, view.layout.aspect) }))

    private fun hoverOver(element: PlaneElement?) {
        if (setHovered(element)) showTooltip()
    }

    private fun setHovered(element: PlaneElement?): Boolean {
        if (element === hovered) return false
        if (element != null && element.key != hovered?.key) screen.sounds.hover?.let(player::playSound)
        hovered?.let { hover(it, false) }
        element?.let { hover(it, true) }
        hovered = element
        return true
    }

    private fun hover(element: PlaneElement, on: Boolean) {
        element.hover(on)
        mirrored(element)?.hover(on)
    }

    private fun mirrored(element: PlaneElement) = mirror.firstOrNull { it.key == element.key }

    /** The edge of a backdrop can be far from the cursor, so its tooltip follows the cursor instead */
    private fun tooltipAnchor() = hovered?.run { if (backdrop) Box(cursor.x.toDouble(), cursor.y.toDouble(), 0.0, 0.0) else hitBox }

    private fun showTooltip() {
        shownAnchor = tooltipAnchor()
        tooltip = replaceTooltip(tooltip, hovered, view)
        mirrorTooltip = replaceTooltip(mirrorTooltip, hovered?.let(::mirrored), mirrorView)
    }

    private fun replaceTooltip(old: List<PlaneElement>, element: PlaneElement?, view: PlaneView): List<PlaneElement> {
        val new = shownAnchor?.let { element?.tooltipAt(it) }.orEmpty()
        place(old, new, view).forEach(PlaneElement::remove)
        return new
    }

    private fun PlaneElement.tooltipAt(anchor: Box) = runCatching { screen.tooltipOf(this, anchor) }
        .onFailure { abyss.logger.w("Overlay ${screen.postEffect} tooltip of $key failed to build: $it") }
        .getOrNull()

    /**
     * Only the client gets the effect, so the effects other features set on the player stay as they are and nothing is saved with the player.
     * Re-sending the same chain makes the client rebuild it and drop a frame
     */
    private fun applyEffect() {
        val effect = Identifier.fromNamespaceAndPath(screen.postEffect.namespace(), screen.postEffect.value())
        if (effect == shownEffect) return
        shownEffect = effect
        player.toNMS().connection.send(ClientboundPostEffectsPacket(listOf(effect)))
    }

    fun isOpen() = Overlays.session(player) === this

    /** Called on the netty thread */
    private fun onMouseMove(turn: Float, tilt: Float, held: Boolean) {
        abyss.launch {
            if (!isOpen()) return@launch
            if (held) screen.drag(this@OverlaySession, turn, tilt) else hoverOver(target())
        }
    }

    fun click() {
        lastClick = System.currentTimeMillis().takeUnless { it - lastClick < CLICK_DEBOUNCE_MILLIS } ?: return
        val action = hovered?.onClick ?: return
        sound(screen.sounds.click)
        action()
        cursor.hold(screen.holdsCursor(this))
        // The rest of this click is still queued behind an action that took longer than the debounce
        lastClick = System.currentTimeMillis()
    }
}
