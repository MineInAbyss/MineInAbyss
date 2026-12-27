package com.mineinabyss.features.overlay

import com.mineinabyss.idofront.nms.aliases.toNMS
import com.mojang.datafixers.util.Pair
import io.netty.buffer.Unpooled
import net.minecraft.core.component.DataComponents
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.ai.attributes.AttributeInstance
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.DyedItemColor
import net.minecraft.world.item.equipment.EquipmentAssets
import net.minecraft.world.item.equipment.Equippable
import net.minecraft.world.phys.Vec3
import org.bukkit.entity.Player
import kotlin.math.roundToInt

/** Keep DROP and MARKER in sync with overlay_cursor.glsl */
private const val DROP = 1.0
private const val MARKER = 254
private const val MILLIS_PER_TICK = 50

/** A rider of full size has its head over a block above the eye, and under a low ceiling the client covers the screen with the block it is in */
private const val RIDER_SCALE = 0.0625

/**
 * A horse only this client knows, which the client itself turns with the mouse.
 * The core shader draws the cursor from the pose of its armor, so no move waits for the server.
 * It rides a display, which keeps floating and currents from moving it in water
 */
class AimHorse(private val player: Player, private val view: PlaneView) {
    private val asset = ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath("mineinabyss", "overlay_cursor"))
    private val anchor = create(EntityTypes.BLOCK_DISPLAY)
    private val horse = create(EntityTypes.SKELETON_HORSE).apply {
        setTamed(true)
        isNoGravity = true
        isInvisible = true
        isSilent = true
        // Without this the space bar rears the horse, which tilts the armor the shader measures
        isNoAi = true
        getAttribute(Attributes.MOVEMENT_SPEED)?.baseValue = 0.0
        getAttribute(Attributes.JUMP_STRENGTH)?.baseValue = 0.0
        // A single point rounds down to no hearts, so the client keeps showing the food bar
        getAttribute(Attributes.MAX_HEALTH)?.baseValue = 1.0
    }
    private var turnBackAt = 0L

    fun mount() {
        spawn(anchor)
        spawn(horse)
        horse.entityData.nonDefaultValues?.let { send(ClientboundSetEntityDataPacket(horse.id, it)) }
        send(ClientboundUpdateAttributesPacket(horse.id, horse.attributes.syncableAttributes))
        equip(EquipmentSlot.SADDLE, saddle())
        showCursor(true)
        sendScale(AttributeInstance(Attributes.SCALE) {}.apply { baseValue = RIDER_SCALE })
        seat(anchor, horse.id)
        seat(horse, player.entityId)
    }

    fun showCursor(shown: Boolean) = equip(EquipmentSlot.BODY, if (shown) armor() else ItemStack.EMPTY)

    fun turn(yaw: Float, pitch: Float) = send(ClientboundPlayerRotationPacket(yaw, true, pitch, true))

    /** The shader knows no history, so an aim past the edge is turned back or the way back would be a dead zone */
    fun turnBack(yaw: Float, pitch: Float) {
        if (yaw == 0f && pitch == 0f) return
        val now = System.currentTimeMillis()
        if (now < turnBackAt) return
        turnBackAt = now + player.ping + MILLIS_PER_TICK
        turn(yaw, pitch)
    }

    fun remove() {
        send(ClientboundRemoveEntitiesPacket(horse.id, anchor.id))
        player.toNMS().getAttribute(Attributes.SCALE)?.let(::sendScale)
    }

    private fun sendScale(scale: AttributeInstance) = send(ClientboundUpdateAttributesPacket(player.entityId, listOf(scale)))

    private fun <T : Entity> create(type: EntityType<T>) = checkNotNull(type.create(view.eye.world.toNMS(), EntitySpawnReason.COMMAND))

    private fun spawn(entity: Entity) {
        val eye = view.eye
        send(ClientboundAddEntityPacket(entity.id, entity.uuid, eye.x, eye.y - DROP, eye.z, 0f, eye.yaw, entity.type, 0, Vec3.ZERO, eye.yaw.toDouble()))
    }

    private fun equip(slot: EquipmentSlot, item: ItemStack) = send(ClientboundSetEquipmentPacket(horse.id, listOf(Pair.of(slot, item))))

    /** The client only steers a saddled horse, and draws no saddle without an asset */
    private fun saddle() = ItemStack(Items.SADDLE).apply {
        set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.SADDLE).build())
    }

    private fun armor() = ItemStack(Items.LEATHER_HORSE_ARMOR).apply {
        val fit = (view.fit * 255).roundToInt().coerceIn(0, 255)
        val yaw = (view.eye.yaw / PACKET_ANGLE).roundToInt() and 255
        set(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.BODY).setAsset(asset).build())
        set(DataComponents.DYED_COLOR, DyedItemColor((MARKER shl 16) or (fit shl 8) or yaw))
    }

    private fun seat(vehicle: Entity, passenger: Int) {
        val buffer = FriendlyByteBuf(Unpooled.buffer())
        buffer.writeVarInt(vehicle.id)
        buffer.writeVarIntArray(intArrayOf(passenger))
        send(ClientboundSetPassengersPacket.STREAM_CODEC.decode(buffer))
    }

    private fun send(packet: Packet<*>) = player.toNMS().connection.send(packet)
}
