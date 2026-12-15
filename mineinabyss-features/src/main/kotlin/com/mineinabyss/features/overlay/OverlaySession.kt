package com.mineinabyss.features.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.emojy.config.Emote
import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.freeze
import com.mineinabyss.features.helpers.hideCosmeticBackpack
import com.mineinabyss.features.helpers.hideHands
import com.mineinabyss.features.helpers.showCosmeticBackpack
import com.mineinabyss.features.helpers.viewThrough
import com.mineinabyss.idofront.nms.aliases.toNMS
import com.mineinabyss.idofront.textcomponents.miniMsg
import com.mineinabyss.idofront.time.ticks
import kotlinx.coroutines.delay
import net.kyori.adventure.key.Key
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.block.Block
import org.bukkit.block.TileState
import org.bukkit.block.data.BlockData
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import kotlin.math.abs
import kotlin.math.sign

private val AIR = Material.AIR.createBlockData()
private const val SCREEN_ASPECT = 16f / 9f

/**
 * @property mirror F5 cannot be canceled, so the front view gets its own copy of the page behind the player
 * @property tipX Precomputed along with tipY, since the emote cache is not safe to read from the netty thread
 */
class OverlaySession(
    val player: Player,
    @Volatile var screen: OverlayScreen,
    val camera: ArmorStand,
    val cursor: ClientDisplay,
    val mirrorCursor: ClientDisplay,
    val view: PlaneView,
    val mirrorView: PlaneView,
    val origin: Location,
    val cleared: List<Block>,
    val fallDistance: Float,
    cursorEmote: Emote,
) {
    var elements: List<PlaneElement> = emptyList()
        private set
    var mirror: List<PlaneElement> = emptyList()
        private set
    var hovered: PlaneElement? = null
        private set
    internal val lingering = mutableListOf<PlaneElement>()
    @Volatile private var cx = 0.5f
    @Volatile private var cy = 0.5f
    @Volatile private var held = false
    @Volatile private var steering = Steering.WAITING
    private var lastYaw = 0f
    private var lastPitch = 0f
    private val axisX = CursorAxis()
    private val axisY = CursorAxis()
    private var lastClick = 0L
    private var shownContent: Any? = null
    private var shown = false
    private val hidden = mutableSetOf<Entity>()
    private val fakes = cleared.associateWith { AIR }.toMutableMap()
    private val tip = Emotes.bounds(cursorEmote)
    private val near = PlaneLayout.PLANE_DISTANCE / PlaneLayout.NEAR_DISTANCE
    private val tipX = view.layout.textWidth(Emotes.width(cursorEmote) / 2.0 - tip.left, screen.cursorScale) * near
    private val tipY = view.layout.glyphRow(cursorEmote.ascent, tip.top, screen.cursorScale) * near

    /** Rotation packets sent before the camera switch still carry the player's old facing */
    private enum class Steering { WAITING, SEEDING, STEERING }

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
     * The client only reports rotation while riding its camera entity.
     * Mounting after the switch keeps the view from ever rendering at rider height
     */
    fun show() {
        hideNearby()
        resendFakes()
        player.viewThrough(camera)
        // A frozen player's own camera zooms in from the zero movement speed, the stand's camera does not
        player.freeze(Overlays.heldKey)
        camera.addPassenger(player)
        placeCursor()
        listOf(cursor, mirrorCursor).forEach(ClientDisplay::spawn)
        shown = true
        steering = Steering.SEEDING
        refresh()
        abyss.launch {
            while (isOpen()) {
                delay(Overlays.config.hideInterval)
                if (isOpen()) {
                    hideNearby()
                    resendFakes()
                }
            }
        }
    }

    /**
     * The page shader cannot tell world pixels from content between its floor and cutoff.
     * Riders are hidden with their whole group, and entities another plugin hid stay untouched
     */
    private fun hideNearby() {
        if (!screen.hidesNearby) return
        val eye = view.eye.toVector()
        val facing = view.eye.direction
        val margin = Overlays.config.hideMargin
        fun reach(fit: Double) = screen.shaderCutoff * fit + margin
        val outer = reach(maxOf(view.fit, mirrorView.fit))
        view.eye.getNearbyEntities(outer, outer, outer)
            .filter { entity ->
                val offset = entity.boundingBox.offsetFrom(eye)
                offset.length() < reach(if (offset.dot(facing) >= 0) view.fit else mirrorView.fit)
            }
            .map { generateSequence(it, Entity::getVehicle).last() }
            .distinct()
            .filter { it !== camera && it !== player }
            .flatMap { it.withPassengers() }
            .filter { it.isVisibleByDefault && player.canSee(it) }
            .forEach { entity ->
                player.hideEntity(abyss, entity)
                hidden += entity
                if (entity is Player) {
                    // Paper drops hidden players from the tab list
                    player.toNMS().run {
                        connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(listOf(entity.toNMS()), this))
                    }
                    if (abyss.isHMCCosmeticsEnabled) entity.hideCosmeticBackpack(player)
                }
            }
    }

    private fun BoundingBox.offsetFrom(point: Vector) =
        Vector(point.x.coerceIn(minX, maxX), point.y.coerceIn(minY, maxY), point.z.coerceIn(minZ, maxZ)).subtract(point)

    private fun Entity.withPassengers(): List<Entity> = listOf(this) + passengers.flatMap { it.withPassengers() }

    /** Cleared blocks are air for this player, so they can hold a fake block like real air */
    fun canFake(block: Block) = block.type.isAir || block in cleared

    fun fake(block: Block, data: BlockData) {
        fakes[block] = data
        player.sendBlockChange(block.location, data)
    }

    fun unfake(block: Block) {
        if (block in cleared) return fake(block, AIR)
        fakes.remove(block)
        player.sendBlockChange(block.location, block.blockData)
    }

    /** A block update from the server would bring the real block back */
    private fun resendFakes() = fakes.forEach { (block, data) -> player.sendBlockChange(block.location, data) }

    fun restoreBlocks() {
        fakes.keys.forEach { block ->
            player.sendBlockChange(block.location, block.blockData)
            (block.state as? TileState)?.let { player.sendBlockUpdate(block.location, it) }
        }
        fakes.clear()
    }

    fun showHidden() {
        hidden.forEach { entity ->
            player.showEntity(abyss, entity)
            if (entity is Player && abyss.isHMCCosmeticsEnabled) entity.showCosmeticBackpack(player)
        }
        hidden.clear()
    }

    /** Paper only sends a leaving player's tab list removal to players who can see them */
    fun forget(quitter: Player) {
        if (hidden.remove(quitter)) player.toNMS().connection.send(ClientboundPlayerInfoRemovePacket(listOf(quitter.uniqueId)))
    }

    fun refresh() {
        if (!shown) return
        val built = runCatching { screen.build(this) }.getOrElse { error ->
            abyss.logger.w("Overlay ${screen.postEffect} failed to build: $error")
            close()
            return
        }
        val mirrored = runCatching { screen.build(this) }
            .onFailure { abyss.logger.w("Overlay ${screen.postEffect} mirror failed to build: $it") }
            .getOrDefault(emptyList())
        applyEffect()
        val leftovers = place(elements, built, view) + place(mirror, mirrored, mirrorView)
        elements = built
        mirror = mirrored
        shownContent = screen.content.also { content ->
            if (content != null && content == shownContent) removeLater(leftovers) else leftovers.forEach(PlaneElement::remove)
        }
        held = screen.holdsCursor(this)
        // Inventory syncs during the session bring the real hotbar back
        player.hideHands()
        setHovered(target())
        hint()
    }

    /** Close removes whatever is still lingering, since a plugin disable cancels the delayed removal */
    private fun removeLater(leftovers: List<PlaneElement>) {
        lingering += leftovers
        abyss.launch {
            delay(2.ticks)
            lingering -= leftovers.toSet()
            leftovers.forEach(PlaneElement::remove)
        }
    }

    private fun place(old: List<PlaneElement>, new: List<PlaneElement>, view: PlaneView) = old.toMutableList().also { spare ->
        new.forEach { element ->
            spare.firstOrNull { it.key == element.key && element.adopt(it, view) }?.let(spare::remove) ?: element.spawn(player, view)
        }
    }

    private fun target() = elements.filter { it.clickable && it.contains(cx, cy) }.minByOrNull { it.hitBox.distanceSq(cx, cy, view.layout.aspect) }

    private fun hoverOver(element: PlaneElement?) {
        if (setHovered(element)) hint()
    }

    private fun setHovered(element: PlaneElement?): Boolean {
        if (element === hovered) return false
        hovered?.let { hover(it, false) }
        element?.let { hover(it, true) }
        hovered = element
        return true
    }

    private fun hover(element: PlaneElement, on: Boolean) {
        element.hover(on)
        mirror.firstOrNull { it.key == element.key }?.hover(on)
    }

    /**
     * Re-sending the same chain makes the client rebuild it and drop a frame.
     * A changed chain is sent right away, since it would otherwise trail the content until the next player tick
     */
    private fun applyEffect() = player.postEffects().takeUnless { it.values() == listOf(screen.postEffect) }?.run {
        clear()
        add(screen.postEffect)
        update()
    }

    fun hint() = player.sendActionBar(screen.hint(hovered).miniMsg())

    fun isOpen() = Overlays.session(player) === this

    /** Called on the netty thread */
    fun look(yaw: Float, pitch: Float) {
        val turn = wrap(yaw - lastYaw)
        val tilt = pitch - lastPitch
        lastYaw = yaw
        lastPitch = pitch
        if (steering != Steering.STEERING) {
            if (steering == Steering.SEEDING) steering = Steering.STEERING
            return
        }
        val holding = held
        if (holding) settle() else steer(turn, tilt)
        abyss.launch {
            if (!isOpen()) return@launch
            if (holding) screen.drag(this@OverlaySession, turn, tilt) else hoverOver(target())
        }
    }

    fun click() {
        lastClick = System.currentTimeMillis().takeUnless { it - lastClick < Overlays.config.clickDebounce.inWholeMilliseconds } ?: return
        val action = hovered?.onClick ?: return
        sound(screen.sounds.click)
        action()
        held = screen.holdsCursor(this)
    }

    /** The client glides a display to each new position over its next tick, so the cursor leads by a tick of movement */
    @Synchronized
    private fun steer(turn: Float, tilt: Float) {
        cx = (cx + axisX.step(turn / (screen.pitchRange * SCREEN_ASPECT))).coerceIn(-0.3f, 1.3f)
        cy = (cy + axisY.step(tilt / screen.pitchRange)).coerceIn(-0.2f, 1.2f)
        placeCursor()
    }

    private fun settle() {
        axisX.reset()
        axisY.reset()
    }

    /** Runs on the main thread from show and on the netty thread from steer, the lock keeps a stale position from being sent last */
    @Synchronized
    fun placeCursor() {
        val x = cx + tipX
        val y = cy + tipY
        cursor.moveTo(view.at(x, y, PlaneLayout.NEAR_DISTANCE))
        mirrorCursor.moveTo(mirrorView.at(x, y, PlaneLayout.NEAR_DISTANCE))
    }

    private fun wrap(degrees: Float) = ((degrees + 180f) % 360f + 360f) % 360f - 180f
}

private class CursorAxis {
    private var last = 0f
    private var lead = 0f

    fun step(move: Float): Float {
        val step = leadStep(move)
        lead = kept(move) + step - move
        last = move
        return step
    }

    fun reset() {
        last = 0f
        lead = 0f
    }

    private fun kept(move: Float) = if (move == 0f || move * lead < 0f) 0f else lead

    private fun leadStep(move: Float): Float {
        if (move == 0f) return 0f
        val shared = if (move * last <= 0f) 0f else sign(move) * minOf(abs(move), abs(last))
        val step = move + shared - kept(move)
        return if (step * move < 0f || abs(step) < abs(move) / 2) move / 2 else step
    }
}
