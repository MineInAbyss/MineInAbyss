package com.mineinabyss.features.overlay

import com.mineinabyss.features.helpers.ClientPacket
import com.mineinabyss.idofront.nms.aliases.toNMS
import com.mojang.datafixers.util.Pair
import io.netty.buffer.Unpooled
import net.minecraft.core.component.DataComponents
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.common.ClientboundPingPacket
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.network.protocol.game.ClientboundBundlePacket
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket
import net.minecraft.network.protocol.game.ClientboundGameEventPacket
import net.minecraft.network.protocol.game.ClientboundPlayerRotationPacket
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket
import net.minecraft.network.protocol.game.ClientboundSetPassengersPacket
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket
import net.minecraft.network.syncher.SynchedEntityData
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityType
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.AttributeInstance
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.DyedItemColor
import net.minecraft.world.item.equipment.EquipmentAssets
import net.minecraft.world.item.equipment.Equippable
import net.minecraft.world.level.gamerules.GameRules
import net.minecraft.world.phys.Vec3
import org.bukkit.entity.Player
import kotlin.math.abs
import kotlin.math.roundToInt

/** Keep DROP and MARKER in sync with overlay_cursor.glsl */
private const val DROP = 1.0
private const val MARKER = 254
internal const val MILLIS_PER_TICK = 50

/** A rider of full size has its head over a block above the eye, and under a low ceiling the client covers the screen with the block it is in */
private const val RIDER_SCALE = 0.0625

/** Outside every client's loaded chunks, since a boat that ticks clamps its rider's yaw even with a screen open */
private const val BOAT_DISTANCE = 100_000.0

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
    private val boat = create(EntityTypes.OAK_BOAT)
    private var turnBackAt = 0L

    init {
        val eye = view.eye
        listOf(anchor, horse).forEach { it.snapTo(eye.x, eye.y - DROP, eye.z, eye.yaw, 0f) }
        boat.setPos(eye.x + BOAT_DISTANCE, eye.y, eye.z)
    }

    fun mount() {
        listOf(anchor, horse, boat).forEach(::spawn)
        horse.entityData.nonDefaultValues?.let { send(ClientboundSetEntityDataPacket(horse.id, it)) }
        send(ClientboundUpdateAttributesPacket(horse.id, horse.attributes.syncableAttributes))
        equip(EquipmentSlot.SADDLE, saddle())
        showCursor(true)
        sendScale(AttributeInstance(Attributes.SCALE) {}.apply { baseValue = RIDER_SCALE })
        send(riders(anchor, horse.id))
        send(riders(horse, player.entityId))
    }

    /** A vehicle that already carries the player somewhere in its stack takes them over without the mount hint and without turning them to its own yaw */
    fun boardBoat(yaw: Float) {
        boat.yRot = yaw
        sendNow(ClientboundEntityPositionSyncPacket.of(boat), riders(boat, horse.id), riders(boat, horse.id, player.entityId))
    }

    /**
     * Takes the player over from the boat in the same way, but a horse turns its rider to its own rotation, with half the pitch it last had from them.
     * Asks for the aim before and after
     */
    fun leaveBoat(pitch: Float) = sendNow(
        *askingAim(), riders(anchor, horse.id), riders(horse, boat.id), riders(horse, player.entityId),
        ClientboundPlayerRotationPacket(0f, true, pitch / 2, true), *askingAim(),
    )

    /**
     * Closes any screen, and the client asks to respawn once if there was none and twice if there was.
     * A player it takes for dead asks on each return to the game, and only the mouse that a screen let go of returns a second time to grab it
     */
    fun closeScreen() = player.toNMS().run {
        val respawnsAtOnce = level().gameRules.get(GameRules.IMMEDIATE_RESPAWN)
        sendNow(
            immediateRespawn(true), health(0f), ClientboundContainerClosePacket(0),
            health(entityData.get(LivingEntity.DATA_HEALTH_ID)), immediateRespawn(respawnsAtOnce), ClientboundPingPacket(boat.id),
        )
    }

    private fun immediateRespawn(on: Boolean) = ClientboundGameEventPacket(ClientboundGameEventPacket.IMMEDIATE_RESPAWN, if (on) 1f else 0f)

    private fun health(health: Float) =
        ClientboundSetEntityDataPacket(player.entityId, listOf(SynchedEntityData.DataValue.create(LivingEntity.DATA_HEALTH_ID, health)))

    /** The client answers with a rotation followed by a pong */
    private fun askingAim() = arrayOf<ClientPacket>(ClientboundPlayerRotationPacket(0f, true, 0f, true), ClientboundPingPacket(boat.id))

    fun isAnswer(pong: Int) = pong == boat.id

    fun showCursor(shown: Boolean) = equip(EquipmentSlot.BODY, if (shown) armor() else ItemStack.EMPTY)

    fun turn(yaw: Float, pitch: Float) = sendNow(ClientboundPlayerRotationPacket(yaw, true, pitch, true))

    /**
     * The shader knows no history, so an aim past the edge is turned back or the way back would be a dead zone
     * @return False while the last turn may still be on its way
     */
    fun turnBack(yaw: Float, pitch: Float): Boolean {
        if (System.currentTimeMillis() < turnBackAt) return false
        if (abs(yaw) >= MIN_MOUSE_TURN || abs(pitch) >= MIN_MOUSE_TURN) turnNow(yaw, pitch)
        return true
    }

    fun turnNow(yaw: Float, pitch: Float) {
        turnBackAt = System.currentTimeMillis() + player.ping + MILLIS_PER_TICK
        // The client answers each one, and a half still stays under half a turn with what the mouse adds to it
        val half = ClientboundPlayerRotationPacket(yaw / 2, true, pitch / 2, true)
        sendNow(half, half)
    }

    fun remove() {
        send(ClientboundRemoveEntitiesPacket(horse.id, anchor.id, boat.id))
        player.toNMS().getAttribute(Attributes.SCALE)?.let(::sendScale)
    }

    private fun sendScale(scale: AttributeInstance) = send(ClientboundUpdateAttributesPacket(player.entityId, listOf(scale)))

    private fun <T : Entity> create(type: EntityType<T>) = checkNotNull(type.create(view.eye.world.toNMS(), EntitySpawnReason.COMMAND))

    private fun spawn(entity: Entity) =
        send(ClientboundAddEntityPacket(entity.id, entity.uuid, entity.x, entity.y, entity.z, entity.xRot, entity.yRot, entity.type, 0, Vec3.ZERO, entity.yRot.toDouble()))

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

    private fun riders(vehicle: Entity, vararg passengers: Int): ClientboundSetPassengersPacket {
        val buffer = FriendlyByteBuf(Unpooled.buffer())
        buffer.writeVarInt(vehicle.id)
        buffer.writeVarIntArray(passengers)
        return ClientboundSetPassengersPacket.STREAM_CODEC.decode(buffer)
    }

    private fun send(packet: Packet<*>) = player.toNMS().connection.send(packet)

    /** Through connection.send, packets from the netty thread would wait for the next tick */
    private fun sendNow(vararg packets: ClientPacket) {
        player.toNMS().connection.connection.channel.writeAndFlush(ClientboundBundlePacket(packets.asList()))
    }
}
