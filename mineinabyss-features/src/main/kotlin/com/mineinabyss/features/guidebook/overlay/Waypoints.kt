package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.deeperworld.sections.section
import com.mineinabyss.idofront.nms.aliases.toNMS
import net.minecraft.core.BlockPos
import net.minecraft.network.protocol.game.ClientboundTrackedWaypointPacket
import net.minecraft.world.waypoints.Waypoint
import org.bukkit.Location
import org.bukkit.entity.Player
import java.util.Optional
import java.util.UUID

class Waypoints {
    private class Marks(val section: String?) {
        val ids = mutableMapOf<String, UUID>()
    }

    private val marks = mutableMapOf<UUID, Marks>()

    fun isMarked(player: Player, place: String) = marks[player.uniqueId]?.ids?.contains(place) == true

    /** @return False when the place is not in the player's section */
    fun toggle(player: Player, place: String, center: Location?, color: Int): Boolean {
        val existing = marks[player.uniqueId]?.ids?.remove(place)
        if (existing != null) {
            hide(player, existing)
            return true
        }
        val section = player.location.section?.key
        if (center == null || center.world != player.world || center.section?.key != section) return false

        val id = UUID.randomUUID()
        marks.getOrPut(player.uniqueId) { Marks(section) }.ids[place] = id
        show(player, id, center, color)
        return true
    }

    fun clear(player: Player) = marks.remove(player.uniqueId)?.ids?.values?.forEach { hide(player, it) }

    fun enterSection(player: Player, section: String?) {
        if (marks[player.uniqueId]?.section != section) clear(player)
    }

    /**
     * Paper has no waypoint API.
     * The client only draws these while the locatorBar gamerule is on
     */
    private fun show(player: Player, id: UUID, location: Location, color: Int) {
        val icon = Waypoint.Icon().apply { this.color = Optional.of(color) }
        val pos = BlockPos(location.blockX, location.blockY, location.blockZ)
        player.toNMS().connection.send(ClientboundTrackedWaypointPacket.addWaypointPosition(id, icon, pos))
    }

    private fun hide(player: Player, id: UUID) = player.toNMS().connection.send(ClientboundTrackedWaypointPacket.removeWaypoint(id))
}
