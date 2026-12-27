package com.mineinabyss.features.advancements

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.features.advancements.map.AdvancementMapMenu
import com.mineinabyss.features.overlay.HEIGHT_GRID
import com.mineinabyss.features.overlay.Overlays
import com.mineinabyss.idofront.nms.PacketListener
import com.mineinabyss.idofront.nms.aliases.toNMS
import com.mineinabyss.idofront.time.ticks
import kotlinx.coroutines.delay
import net.kyori.adventure.key.Key
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.network.protocol.game.ServerboundSeenAdvancementsPacket
import net.minecraft.network.protocol.game.ServerboundSeenAdvancementsPacket.Action
import net.minecraft.world.entity.PositionPath
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** The client opens its advancement screen by itself, and only tells the server when there is a tab to show */
class AdvancementScreenRedirect(private val plugin: JavaPlugin, private val map: AdvancementMapMenu) : Listener {
    private val lastRequests = ConcurrentHashMap<UUID, Long>()
    private val lastToggles = mutableMapOf<UUID, Long>()

    fun register() = PacketListener.interceptServerbound(plugin, PACKET_KEY) { packet, player: Player? ->
        if (player != null && abyss.isEnabled && packet is ServerboundSeenAdvancementsPacket && packet.action == Action.OPENED_TAB) {
            // The connection would hold it back until the next tick, with the vanilla screen still open
            player.toNMS().run { connection.connection.channel.writeAndFlush(ClientboundContainerClosePacket(inventoryMenu.containerId)) }
            // Timed on the netty thread, since a lagging server gets to several key repeats at once
            val now = System.currentTimeMillis()
            val sinceLast = now - (lastRequests.put(player.uniqueId, now) ?: 0)
            abyss.launch { if (player.isConnected && !player.isDead) replaceScreen(player, now, sinceLast) }
        }
        packet
    }

    fun unregister() = PacketListener.unregisterListener(Key.key(plugin.name.lowercase(), PACKET_KEY))

    @EventHandler
    fun PlayerQuitEvent.forget() {
        lastRequests -= player.uniqueId
        lastToggles -= player.uniqueId
    }

    private suspend fun replaceScreen(player: Player, now: Long, sinceLast: Long) {
        // Without an open container this would close whatever screen the client opened since
        if (player.toNMS().run { containerMenu !== inventoryMenu }) player.closeInventory()

        val isOpen = Overlays.session(player)?.screen is AdvancementMapMenu.Screen
        val sinceToggle = now - (lastToggles[player.uniqueId] ?: 0)
        // With the map closed, a held key that is ignored would flash the vanilla screen on every repeat
        when {
            isOpen && sinceToggle < FIRST_REPEAT_MILLIS -> return
            isOpen && sinceLast < REPEAT_MILLIS -> return
            sinceToggle < REPEAT_MILLIS -> return
        }

        lastToggles[player.uniqueId] = now
        if (isOpen) return Overlays.close(player)

        map.open(player)
        Overlays.session(player)?.let { hideRepeats(player, it.camera) }
    }

    /** The shaders in advancement_screen.glsl hide the vanilla screen while the camera is half a step above its grid, too little to see */
    private suspend fun hideRepeats(player: Player, camera: ArmorStand) {
        // The first tick of a new entity sends its real position, which would undo this
        delay(1.ticks)
        player.showRaised(camera, 0.5 / HEIGHT_GRID)
        while (System.currentTimeMillis() - (lastRequests[player.uniqueId] ?: return) < FIRST_REPEAT_MILLIS) delay(1.ticks)
        if (camera.isValid) player.showRaised(camera, 0.0)
    }

    private fun Player.showRaised(camera: ArmorStand, height: Double) {
        val stand = camera.toNMS()
        toNMS().connection.send(ClientboundEntityPositionSyncPacket.of(stand, PositionPath.of(stand.position().add(0.0, height, 0.0))))
    }

    private companion object {
        const val PACKET_KEY = "advancement_screen_read"

        /** A held key opens the screen again after up to 660 ms */
        const val FIRST_REPEAT_MILLIS = 750

        /** The client reports its tab several times while opening, and a key that is held further opens the screen on every other repeat */
        const val REPEAT_MILLIS = 200
    }
}
