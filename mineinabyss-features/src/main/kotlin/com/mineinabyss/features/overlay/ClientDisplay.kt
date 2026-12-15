package com.mineinabyss.features.overlay

import com.mineinabyss.idofront.nms.aliases.toNMS
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.PositionMoveRotation
import net.minecraft.world.phys.Vec3
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.entity.TextDisplay

/**
 * Never added to the world, since the tracker resyncs real entities every 60 ticks and would undo the moves sent here.
 * Safe to move from the netty thread
 */
class ClientDisplay(private val player: Player, at: Location, configure: TextDisplay.() -> Unit) {
    private val handle = Display.TextDisplay(EntityTypes.TEXT_DISPLAY, at.world.toNMS()).apply {
        (bukkitEntity as TextDisplay).configure()
    }
    private var target = Vec3(at.x, at.y, at.z)
    private var spawned = false

    /** Spawns at the last moveTo target, since a later teleport would make the client glide it there over a tick */
    @Synchronized
    fun spawn() {
        handle.run {
            send(ClientboundAddEntityPacket(id, uuid, target.x, target.y, target.z, 0f, 0f, type, 0, Vec3.ZERO, 0.0))
            entityData.nonDefaultValues?.let { send(ClientboundSetEntityDataPacket(id, it)) }
        }
        spawned = true
    }

    @Synchronized
    fun moveTo(at: Location) {
        target = Vec3(at.x, at.y, at.z)
        if (spawned) send(ClientboundTeleportEntityPacket(handle.id, PositionMoveRotation(target, Vec3.ZERO, 0f, 0f), emptySet(), false))
    }

    @Synchronized
    fun remove() {
        if (spawned) send(ClientboundRemoveEntitiesPacket(handle.id))
        spawned = false
    }

    private fun send(packet: Packet<*>) = player.toNMS().connection.send(packet)
}
