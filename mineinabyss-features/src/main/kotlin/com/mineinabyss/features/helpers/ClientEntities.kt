package com.mineinabyss.features.helpers

import com.mineinabyss.idofront.nms.aliases.toNMS
import it.unimi.dsi.fastutil.ints.IntArrayList
import net.minecraft.network.protocol.BundlerInfo
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientGamePacketListener
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.world.entity.Display
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.Interaction
import net.minecraft.world.phys.Vec3
import org.bukkit.World
import org.bukkit.craftbukkit.CraftWorld
import org.bukkit.entity.Player

internal typealias ClientPacket = Packet<in ClientGamePacketListener>

/** Entities are only built to pack their data into packets, they are never added to a world */
internal object ClientEntities {
    fun itemDisplay(world: World) = Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, world.handle)
    fun textDisplay(world: World) = Display.TextDisplay(EntityTypes.TEXT_DISPLAY, world.handle)
    fun blockDisplay(world: World) = Display.BlockDisplay(EntityTypes.BLOCK_DISPLAY, world.handle)
    fun interaction(world: World) = Interaction(EntityTypes.INTERACTION, world.handle)

    fun spawn(entity: Entity, id: Int = entity.id): List<ClientPacket> = listOf(
        ClientboundAddEntityPacket(id, entity.uuid, entity.x, entity.y, entity.z, entity.xRot, entity.yRot, entity.type, 0, Vec3.ZERO, entity.yRot.toDouble()),
        data(entity, id),
    )

    fun data(entity: Entity, id: Int = entity.id): ClientPacket = ClientboundSetEntityDataPacket(id, entity.entityData.nonDefaultValues.orEmpty())

    fun send(player: Player, packets: List<ClientPacket>) {
        if (packets.isEmpty() || !player.isOnline) return

        val connection = player.toNMS().connection
        packets.chunked(BundlerInfo.BUNDLE_SIZE_LIMIT).forEach { connection.send(ClientboundBundlePacket(it)) }
    }

    fun remove(player: Player, ids: Collection<Int>) {
        if (ids.isEmpty() || !player.isOnline) return

        player.toNMS().connection.send(ClientboundRemoveEntitiesPacket(IntArrayList(ids)))
    }

    private val World.handle get() = (this as CraftWorld).handle
}
