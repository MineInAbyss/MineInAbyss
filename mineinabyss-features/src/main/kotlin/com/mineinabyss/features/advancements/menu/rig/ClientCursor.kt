package com.mineinabyss.features.advancements.menu.rig

import com.mojang.datafixers.util.Pair
import io.netty.buffer.Unpooled
import net.minecraft.core.component.DataComponents
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.game.*
import net.minecraft.resources.Identifier
import net.minecraft.resources.ResourceKey
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.EntitySpawnReason
import net.minecraft.world.entity.EntityTypes
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.world.entity.ai.attributes.Attributes
import net.minecraft.world.entity.animal.equine.Horse
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.DyedItemColor
import net.minecraft.world.item.equipment.EquipmentAssets
import net.minecraft.world.item.equipment.Equippable
import net.minecraft.world.phys.Vec3
import org.bukkit.Location

class ClientCursor private constructor(
    private val owner: ServerPlayer,
    private val horseId: Int
) {
    fun remove() {
        owner.connection.send(ClientboundRemoveEntitiesPacket(horseId))
    }

    companion object {
        private const val MARKER_COLOR = 0xFE01FD // the shader reads it
        private val CURSOR_ASSET = ResourceKey.create(
            EquipmentAssets.ROOT_ID,
            Identifier.fromNamespaceAndPath("exp", "cursor")
        )

        fun spawn(owner: ServerPlayer, loc: Location): ClientCursor {
            val horse = buildHorse(owner, loc)
            val connection = owner.connection

            connection.send(
                ClientboundAddEntityPacket(
                    horse.id, horse.uuid, loc.x, loc.y, loc.z, 0f, loc.yaw,
                    EntityTypes.HORSE, 0, Vec3.ZERO, loc.yaw.toDouble(),
                ),
            )
            horse.entityData.nonDefaultValues?.let {
                connection.send(
                    ClientboundSetEntityDataPacket(horse.id, it)
                )
            }
            val equipment = listOf(
                Pair.of(EquipmentSlot.SADDLE, invisibleSaddle()),
                Pair.of(EquipmentSlot.BODY, markerArmor()),
            )
            connection.send(ClientboundSetEquipmentPacket(horse.id, equipment))
            connection.send(
                ClientboundUpdateAttributesPacket(
                    horse.id,
                    horse.attributes.syncableAttributes
                )
            )
            connection.send(passengersPacket(horse.id, owner.id))

            return ClientCursor(owner, horse.id)
        }

        private fun buildHorse(owner: ServerPlayer, loc: Location): Horse {
            val horse = checkNotNull(
                EntityTypes.HORSE.create(
                    owner.level(),
                    EntitySpawnReason.COMMAND
                )
            )
            horse.setTamed(true)
            horse.isNoGravity = true
            horse.isInvisible = true // only hides the horse itself, the armor that draws the cursor still shows
            horse.getAttribute(Attributes.MOVEMENT_SPEED)?.baseValue = 0.0
            horse.setPos(loc.x, loc.y, loc.z)
            return horse
        }

        private fun invisibleSaddle(): ItemStack {
            val saddle = ItemStack(Items.SADDLE)
            saddle.set(
                DataComponents.EQUIPPABLE,
                Equippable.builder(EquipmentSlot.SADDLE).build()
            )
            return saddle
        }

        private fun markerArmor(): ItemStack {
            val armor = ItemStack(Items.LEATHER_HORSE_ARMOR)
            armor.set(
                DataComponents.EQUIPPABLE,
                Equippable.builder(EquipmentSlot.BODY).setAsset(CURSOR_ASSET)
                    .build()
            )
            armor.set(DataComponents.DYED_COLOR, DyedItemColor(MARKER_COLOR))
            return armor
        }

        private fun passengersPacket(
            vehicleId: Int,
            passengerId: Int
        ): ClientboundSetPassengersPacket {
            val buffer = FriendlyByteBuf(Unpooled.buffer())
            buffer.writeVarInt(vehicleId)
            buffer.writeVarIntArray(intArrayOf(passengerId))
            return ClientboundSetPassengersPacket.STREAM_CODEC.decode(buffer)
        }
    }
}
