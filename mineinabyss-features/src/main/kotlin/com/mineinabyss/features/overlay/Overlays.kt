package com.mineinabyss.features.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.dependencies.scope
import com.mineinabyss.features.abyss
import com.mineinabyss.features.custom_hud.CustomHudFeature
import com.mineinabyss.features.helpers.releaseAttribute
import com.mineinabyss.features.helpers.resetCamera
import com.mineinabyss.features.helpers.showSelf
import com.mineinabyss.features.helpers.spawnStand
import com.mineinabyss.features.helpers.unfreeze
import com.mineinabyss.features.helpers.zeroAttribute
import com.mineinabyss.features.helpers.zeroCameraDistance
import com.mineinabyss.idofront.messaging.error
import com.mineinabyss.idofront.nms.aliases.toNMS
import com.mineinabyss.idofront.time.ticks
import kotlinx.coroutines.delay
import net.kyori.adventure.text.Component
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.phys.Vec3
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** A player teleported further than this after closing was moved by something else and stays where they are */
private const val RESTORE_RADIUS = 3.0

object Overlays {
    private val sessions = ConcurrentHashMap<UUID, OverlaySession>()
    internal val heldKey = NamespacedKey("mineinabyss", "overlay/held")

    /** The player stays its own camera until show(), so jumping or falling would move the view right before it switches */
    private val heldAttributes = listOf(Attribute.CAMERA_DISTANCE, Attribute.JUMP_STRENGTH, Attribute.GRAVITY)

    fun session(player: Player) = sessions[player.uniqueId]

    fun open(player: Player, screen: OverlayScreen, eye: Location? = null) {
        if (player.gameMode == GameMode.SPECTATOR) return player.error("This cannot be opened while spectating")
        if (player.isSleeping) return player.error("This cannot be opened while sleeping")
        if (player.isGliding) return player.error("This cannot be opened while gliding")
        val safeFall = player.getAttribute(Attribute.SAFE_FALL_DISTANCE)?.value ?: 3.0
        if (player.fallDistance > safeFall) return player.error("This cannot be opened while falling")
        val current = sessions[player.uniqueId]
        if (player.isInsideVehicle && player.vehicle !== current?.camera) return player.error("This cannot be opened while riding")
        if (current != null && eye == null && current.screen::class == screen::class && current.view.layout == screen.layout) {
            current.screen = screen
            return current.refresh()
        }
        close(player)
        // A menu button in the player's own inventory leaves it open on the client
        player.closeInventory()
        screen.sounds.play(player, screen.sounds.open)
        start(player, screen, eye)
    }

    fun forget(quitter: Player) = sessions.values.forEach { it.nearby.forget(quitter) }

    fun closeAll(filter: (OverlayScreen) -> Boolean = { true }) =
        sessions.values.filter { filter(it.screen) }.forEach(OverlaySession::close)

    private fun start(player: Player, screen: OverlayScreen, fixedEye: Location?) {
        val origin = player.location
        val placement = placeCamera(player, screen, fixedEye)
        val eye = placement.view.eye
        player.setRotation(eye.yaw, eye.pitch)
        val camera = spawnStand(player, eye.clone().subtract(0.0, player.eyeHeight, 0.0)) { stand ->
            stand.setRotation(eye.yaw, eye.pitch)
            stand.zeroCameraDistance()
            // A stand's eyes sit higher than a player's, so the client camera would ease between the two after the switch
            stand.getAttribute(Attribute.SCALE)?.baseValue = player.eyeHeight / stand.eyeHeight
        }
        val session = OverlaySession(
            player, screen, camera,
            view = placement.view,
            mirrorView = placement.mirrorView,
            origin = origin,
            cleared = placement.cleared,
            fallDistance = player.fallDistance,
        )
        sessions[player.uniqueId] = session
        player.suppressCustomHud(true)
        hold(player)
        OverlayPacketHandler.install(player)
        // The client ticks its camera before its entities, so the stand needs a client tick to apply its scale before it becomes the camera
        abyss.launch {
            delay(2.ticks)
            if (session.isOpen()) session.show()
        }
    }

    fun close(player: Player) {
        val session = sessions.remove(player.uniqueId) ?: return
        OverlayPacketHandler.uninstall(player)
        player.resetCamera()
        session.cursor.remove()
        session.nearby.show()
        session.restoreBlocks()
        restore(player, session)
        session.removeElements()
        session.camera.remove()
        player.unfreeze(heldKey)
        release(player)
        player.updateInventory()
        // The swallowed hotbar packets left the client on another slot
        player.inventory.heldItemSlot = player.inventory.heldItemSlot
        player.postEffects().update()
        player.showSelf()
        player.suppressCustomHud(false)
        player.sendActionBar(Component.empty())
        session.sound(session.screen.sounds.close)
    }

    private fun Player.suppressCustomHud(hidden: Boolean) = abyss.scope.getOrNull(CustomHudFeature)?.suppress(this, hidden)

    private fun hold(player: Player) {
        heldAttributes.forEach { player.zeroAttribute(it, heldKey) }
        player.toNMS().run {
            connection.send(ClientboundSetEntityMotionPacket(id, Vec3.ZERO))
            syncMovement()
        }
    }

    private fun release(player: Player) {
        heldAttributes.forEach { player.releaseAttribute(it, heldKey) }
        player.toNMS().syncMovement()
    }

    /** The tracker would only sync these on its next tick, leaving the client a tick of movement, or of speed based FOV after close */
    private fun ServerPlayer.syncMovement() =
        connection.send(ClientboundUpdateAttributesPacket(id, listOf(Attributes.MOVEMENT_SPEED, Attributes.JUMP_STRENGTH, Attributes.GRAVITY).mapNotNull { getAttribute(it) }))

    /**
     * Vanilla drops a dismounting passenger on top of the stand, inside a low ceiling.
     * When the client dismounted itself, vanilla moves the player after the event
     */
    private fun restore(player: Player, session: OverlaySession) {
        if (!session.shown) return player.setRotation(session.origin.yaw, session.origin.pitch)

        if (player.vehicle === session.camera) {
            if (!player.teleport(session.origin)) player.leaveVehicle()
            player.fallDistance = session.fallDistance
            return
        }
        abyss.launch {
            delay(1.ticks)
            val nearOrigin = player.world == session.origin.world && player.location.distanceSquared(session.origin) < RESTORE_RADIUS * RESTORE_RADIUS
            if (!player.isOnline || player.isDead || !nearOrigin || sessions.containsKey(player.uniqueId)) return@launch
            player.teleport(session.origin)
            player.fallDistance = session.fallDistance
        }
    }

    fun scroll(player: Player, notches: Int) = sessions[player.uniqueId]?.let { it.screen.scroll(it, notches) }

    fun click(player: Player) = sessions[player.uniqueId]?.click()
}
