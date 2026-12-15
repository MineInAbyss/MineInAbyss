package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.idofront.nms.aliases.toNMS
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket
import net.minecraft.world.waypoints.Waypoint
import org.bukkit.Location
import org.bukkit.entity.Player
import java.util.Optional
import java.util.UUID

/**
 * Paper has no waypoint API
 * The client only draws these while the locatorBar gamerule is on
 */
object Waypoints {
    fun show(player: Player, id: UUID, location: Location, color: Int) {
        val icon = Waypoint.Icon().apply { this.color = Optional.of(color) }
        val pos = BlockPos(location.blockX, location.blockY, location.blockZ)
        player.toNMS().connection.send(ClientboundTrackedWaypointPacket.addWaypointPosition(id, icon, pos))
    }

    fun hide(player: Player, id: UUID) = player.toNMS().connection.send(ClientboundTrackedWaypointPacket.removeWaypoint(id))
}
