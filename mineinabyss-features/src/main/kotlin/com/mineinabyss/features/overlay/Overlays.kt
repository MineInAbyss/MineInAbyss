package com.mineinabyss.features.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.dependencies.scope
import com.mineinabyss.features.abyss
import com.mineinabyss.features.custom_hud.CustomHudFeature
import com.mineinabyss.features.helpers.releaseAttribute
import com.mineinabyss.features.helpers.removePostEffects
import com.mineinabyss.features.helpers.resetCamera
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
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.NamespacedKey
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Display
import org.bukkit.entity.Player
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

private const val CURSOR = "overlay_cursor"
private val STALE_EFFECT_PREFIXES = listOf("overlay/")

/** A player teleported further than this after closing was moved by something else and stays where they are */
private const val RESTORE_RADIUS = 3.0

object Overlays {
    private val sessions = ConcurrentHashMap<UUID, OverlaySession>()
    internal val heldKey = NamespacedKey("mineinabyss", "overlay/held")

    /** The player stays its own camera until show(), so jumping or falling would move the view right before it switches */
    private val heldAttributes = listOf(Attribute.CAMERA_DISTANCE, Attribute.JUMP_STRENGTH, Attribute.GRAVITY)

    private val defaultConfig = OverlayConfig()
    val config get() = abyss.scope.getOrNull(OverlayFeature) ?: defaultConfig

    fun session(player: Player) = sessions[player.uniqueId]

    fun open(player: Player, screen: OverlayScreen, eye: Location? = null) {
        if (player.gameMode == GameMode.SPECTATOR) return player.error("This cannot be opened while spectating")
        val safeFall = player.getAttribute(Attribute.SAFE_FALL_DISTANCE)?.value ?: 3.0
        if (player.fallDistance > safeFall) return player.error("This cannot be opened while falling")
        val current = sessions[player.uniqueId]
        if (player.isInsideVehicle && player.vehicle !== current?.camera) return player.error("This cannot be opened while riding")
        val reusable = current?.takeIf { eye == null && it.screen::class == screen::class && it.view.layout == screen.layout }
        if (reusable != null) {
            reusable.screen = screen
            return reusable.refresh()
        }
        close(player)
        screen.sounds.play(player, screen.sounds.open)
        start(player, screen, eye)
    }

    fun forget(quitter: Player) = sessions.values.forEach { it.forget(quitter) }

    fun closeAll(filter: (OverlayScreen) -> Boolean = { true }) =
        sessions.filterValues { filter(it.screen) }.keys.forEach { id -> Bukkit.getPlayer(id)?.let(::close) }

    private fun start(player: Player, screen: OverlayScreen, fixedEye: Location?) {
        val cursorEmote = Emotes.get(CURSOR)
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
        fun cursorAt(view: PlaneView) = ClientDisplay(player, view.at(0.5, 0.5, PlaneLayout.NEAR_DISTANCE)) {
            text(Emotes.component(cursorEmote))
            isSeeThrough = false
            isShadowed = false
            isDefaultBackground = false
            backgroundColor = Color.fromARGB(0, 0, 0, 0)
            billboard = Display.Billboard.CENTER
            brightness = Display.Brightness(15, 15)
            teleportDuration = 1
            transformation = transformation.apply { scale.set(view.scale(screen.cursorScale)) }
        }
        val session = OverlaySession(
            player, screen, camera,
            cursor = cursorAt(placement.view),
            mirrorCursor = cursorAt(placement.mirrorView),
            view = placement.view,
            mirrorView = placement.mirrorView,
            origin = origin,
            cleared = placement.cleared,
            fallDistance = player.fallDistance,
            cursorEmote = cursorEmote,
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
        session.showHidden()
        session.restoreBlocks()
        restore(player, session)
        (session.elements + session.mirror + session.lingering).forEach(PlaneElement::remove)
        session.camera.remove()
        listOf(session.cursor, session.mirrorCursor).forEach(ClientDisplay::remove)
        player.unfreeze(heldKey)
        release(player)
        player.updateInventory()
        // The swallowed hotbar packets left the client on another slot
        player.inventory.heldItemSlot = player.inventory.heldItemSlot
        player.postEffects().clear()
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

    /** Post effects are saved with the player */
    fun clearIfStale(player: Player) {
        if (sessions.containsKey(player.uniqueId)) return
        player.removePostEffects(STALE_EFFECT_PREFIXES)
    }

    fun look(player: Player, yaw: Float, pitch: Float) = sessions[player.uniqueId]?.look(yaw, pitch)

    fun scroll(player: Player, notches: Int) = sessions[player.uniqueId]?.let { it.screen.scroll(it, notches) }

    fun click(player: Player) = sessions[player.uniqueId]?.click()
}
