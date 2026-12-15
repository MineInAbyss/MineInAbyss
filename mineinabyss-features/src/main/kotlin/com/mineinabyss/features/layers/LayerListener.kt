package com.mineinabyss.features.layers

//import com.mineinabyss.eternalfortune.api.events.PlayerCreateGraveEvent
import com.destroystokyo.paper.event.player.PlayerPostRespawnEvent
import com.mineinabyss.deeperworld.datastructures.Region
import com.mineinabyss.deeperworld.datastructures.Section
import com.mineinabyss.deeperworld.deeperWorld
import com.mineinabyss.deeperworld.event.PlayerAscendEvent
import com.mineinabyss.deeperworld.event.PlayerChangeSectionEvent
import com.mineinabyss.deeperworld.event.PlayerDescendEvent
import com.mineinabyss.deeperworld.sections.section
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.helpers.markVisited
import com.mineinabyss.features.hubstorage.isInHub
import com.mineinabyss.idofront.textcomponents.miniMsg
import com.mineinabyss.idofront.time.inWholeTicks
import io.papermc.paper.event.player.PlayerClientLoadedWorldEvent
import net.kyori.adventure.key.Key
import net.kyori.adventure.text.Component
import net.kyori.adventure.title.Title
import net.minecraft.network.protocol.game.ClientboundSetBorderCenterPacket
import net.minecraft.network.protocol.game.ClientboundSetBorderSizePacket
import net.minecraft.world.level.border.WorldBorder
import org.bukkit.Location
import org.bukkit.block.BlockFace
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockFromToEvent
import org.bukkit.event.entity.FoodLevelChangeEvent
import org.bukkit.event.entity.PlayerDeathEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerTeleportEvent
import kotlin.math.max
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration

class LayerListener : Listener {

    private val titleCooldown = Key.key("mineinabyss", "layer_title")

    @EventHandler
    fun PlayerAscendEvent.onPlayerAscend() { sendTitleOnLayerChange() }

    @EventHandler(ignoreCancelled = true)
    fun PlayerDescendEvent.onPlayerDescend() { sendTitleOnLayerChange() }

    private fun PlayerChangeSectionEvent.sendTitleOnLayerChange() {
        if (!deeperWorld.players.canTeleport(player)) return
        if (player.getCooldown(titleCooldown) > 0) return
        val fromLayer = fromSection.layer ?: return
        val toLayer = toSection.layer.takeUnless { it == fromLayer } ?: return
        val times = Title.Times.times(2.5.seconds.toJavaDuration(), 0.5.seconds.toJavaDuration(), 1.seconds.toJavaDuration())

        player.showTitle(Title.title(toLayer.name.miniMsg(), toLayer.subtitle, times))
        player.setCooldown(titleCooldown, 2.seconds.inWholeTicks.toInt())
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerAscendEvent.recordVisit() = player.markVisited(toSection.layer)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerDescendEvent.recordVisit() = player.markVisited(toSection.layer)

    /** Gondolas and warps teleport straight into a layer without a section change */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerTeleportEvent.recordVisit() = player.markVisited(to.layer)

    @EventHandler
    fun PlayerJoinEvent.recordVisit() = player.markVisited(player.location.layer)

    @EventHandler
    fun PlayerPostRespawnEvent.recordVisit() = player.markVisited(respawnedLocation.layer)

    @EventHandler
    fun PlayerAscendEvent.onPlayerChangeSection() { player.sendWorldBorderPackets(toSection) }
    @EventHandler
    fun PlayerDescendEvent.onPlayerChangeSection() { player.sendWorldBorderPackets(toSection) }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun PlayerTeleportEvent.onPlayerTeleport() {
        if (to.world != from.world) return
        player.sendWorldBorderPackets(to.borderSection() ?: return)
    }

    @EventHandler
    fun PlayerClientLoadedWorldEvent.onClientLoadedWorld() {
        player.sendWorldBorderPackets(player.location.borderSection() ?: return)
    }

    @EventHandler
    fun PlayerDeathEvent.appendLayerToDeathMessage() {
        val layerOfDeath =  player.location.section?.layer ?: return
        deathMessage(deathMessage()?.let { Component.textOfChildren(it, Component.space(), layerOfDeath.deathMessage) })
    }

    @EventHandler
    fun FoodLevelChangeEvent.onFoodChange() {
        val player = entity as? Player ?: return
        if (player.isInHub() && player.foodLevel > foodLevel) isCancelled = true
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun BlockFromToEvent.onLiquidFlow() {
        val liquidFlowLimit = block.location.section?.layer?.liquidFlowLimit?.takeIf { it > -1 } ?: return
        var height = 0
        while (block.getRelative(BlockFace.UP, height).type == block.type) height++
        if (height >= liquidFlowLimit) isCancelled = true
    }

    private fun Location.borderSection(): Section? = section ?: deeperWorld.sections.sections
        .filter { it.world == world }
        .minByOrNull { it.region.distanceSquared(this) }

    private fun Region.distanceSquared(location: Location): Double {
        fun axis(value: Double, min: Int, max: Int) = when {
            value < min -> min - value
            value > max + 1 -> value - (max + 1)
            else -> 0.0
        }
        val dx = axis(location.x, min.x, max.x)
        val dy = axis(location.y, min.y, max.y)
        val dz = axis(location.z, min.z, max.z)
        return dx * dx + dy * dy + dz * dz
    }

    // Building a WorldBorder joins voxel shapes and teleports send these often
    private val borderPackets = HashMap<Triple<Double, Double, Double>, Pair<ClientboundSetBorderCenterPacket, ClientboundSetBorderSizePacket>>()

    // Vanilla borders are square, and the extra 2 leaves one block of padding past each side of the region
    private fun Player.sendWorldBorderPackets(section: Section) {
        val region = section.region
        val key = Triple(
            (region.min.x + region.max.x + 1) / 2.0,
            (region.min.z + region.max.z + 1) / 2.0,
            max(region.max.x - region.min.x, region.max.z - region.min.z) + 1 + 2.0,
        )
        val (center, size) = borderPackets.getOrPut(key) {
            val settings = WorldBorder()
            settings.setCenter(key.first, key.second)
            settings.size = key.third
            ClientboundSetBorderCenterPacket(settings) to ClientboundSetBorderSizePacket(settings)
        }

        val connection = (player as CraftPlayer).handle.connection
        connection.send(center)
        connection.send(size)
    }
}
