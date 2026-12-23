package com.mineinabyss.features.achievements.menu.rig

import com.mineinabyss.features.achievements.display.DisplaySpawner
import com.mineinabyss.features.achievements.menu.ui.Screen
import com.mineinabyss.features.helpers.TitleItem
import net.minecraft.network.protocol.common.ClientboundPostEffectsPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket
import net.minecraft.network.protocol.game.ClientboundRemoveMobEffectPacket
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.Entity
import net.minecraft.world.entity.PositionMoveRotation
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.Vec3
import org.bukkit.Location
import org.bukkit.craftbukkit.util.CraftLocation
import org.bukkit.craftbukkit.entity.CraftEntity
import org.bukkit.craftbukkit.entity.CraftPlayer
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Interaction
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player
import org.bukkit.plugin.Plugin
import kotlin.math.floor
import kotlin.math.round

class MenuRig private constructor(
    private val owner: Player,
    val camera: ArmorStand,
    private val seat: ItemDisplay,
    private val clientCursor: ClientCursor,
    private val clickCatcher: Interaction,
    val planeCenter: Location,
    private val lookBeforeOpen: Location,
    private val restoreCustomHud: (() -> Unit)?,
) {
    private val slotBeforeOpen = owner.inventory.heldItemSlot

    fun refreshHiddenHud() {
        hideInventory()
        hideEffects()
    }

    fun hideInventory() {
        val player = (owner as CraftPlayer).handle
        val menu = player.inventoryMenu
        val transparent = CraftItemStack.asNMSCopy(TitleItem.transparentItem)
        val hiddenSlots = List(menu.slots.size) { if (it in HAND_SLOTS) transparent else ItemStack.EMPTY }
        player.connection.send(
            ClientboundContainerSetContentPacket(
                menu.containerId,
                menu.stateId,
                hiddenSlots,
                ItemStack.EMPTY
            )
        )
    }

    fun turnPlayer(yaw: Float, pitch: Float) {
        (owner as CraftPlayer).handle.forceSetRotation(yaw, true, pitch, true)
    }

    private fun hideEffects() {
        val player = (owner as CraftPlayer).handle
        player.activeEffects.forEach {
            player.connection.send(
                ClientboundRemoveMobEffectPacket(player.id, it.effect)
            )
        }
    }

    private fun showEffects() {
        val player = (owner as CraftPlayer).handle
        player.activeEffects.forEach {
            player.connection.send(
                ClientboundUpdateMobEffectPacket(player.id, it, false)
            )
        }
    }

    private fun showBackground() {
        (owner as CraftPlayer).handle.connection.send(
            ClientboundPostEffectsPacket(listOf(BACKGROUND_EFFECT))
        )
    }

    fun close() {
        setCamera(owner, (owner as CraftPlayer).handle)
        owner.handle.sendPostEffects()
        clientCursor.remove()
        seat.removePassenger(owner)
        sendPosition(owner.handle, CraftLocation.toVec3(lookBeforeOpen), lookBeforeOpen)
        owner.inventory.heldItemSlot = slotBeforeOpen
        owner.updateInventory()
        showEffects()
        restoreCustomHud?.invoke()
        camera.remove()
        seat.remove()
        clickCatcher.remove()
    }

    companion object {
        private const val CAMERA_GRID = 64.0
        private const val CAMERA_GRID_SPOT = 0.25

        private const val PACKET_ANGLE = 360f / 256f

        private val BACKGROUND_EFFECT =
            Identifier.fromNamespaceAndPath("exp", "menu_background")

        private const val CLICK_CATCHER_DISTANCE = 0.6

        private val HAND_SLOTS = 36..45

        private fun snapToGrid(v: Double) = (floor(v * CAMERA_GRID) + CAMERA_GRID_SPOT) / CAMERA_GRID

        private fun cameraLocation(player: Player): Location = player.eyeLocation.apply {
            x = snapToGrid(x)
            z = snapToGrid(z)
            yaw = round(yaw / PACKET_ANGLE) * PACKET_ANGLE
            pitch = 0f
        }

        fun open(
            player: Player,
            plugin: Plugin,
            spawner: DisplaySpawner
        ): MenuRig {
            val lookBeforeOpen = player.location
            val camLoc = cameraLocation(player)
            player.setRotation(camLoc.yaw, 0f)

            val planeCenter =
                camLoc.clone().add(camLoc.direction.multiply(Screen.DISTANCE))
                    .setRotation(camLoc.yaw + 180f, 0f)

            val camera = spawner.spawnCamera(player, camLoc, plugin)
            val seatLoc = player.location.clone().add(0.0, 1.0, 0.0)
            val seat = spawner.spawnItemDisplay(
                player,
                seatLoc,
                plugin,
                visible = false
            )
            seat.addPassenger(player)

            val clientCursor =
                ClientCursor.spawn((player as CraftPlayer).handle, seatLoc)

            val clickCatcherLoc = camLoc.clone()
                .add(camLoc.direction.multiply(CLICK_CATCHER_DISTANCE))
            val clickCatcher =
                spawner.spawnClickCatcher(player, clickCatcherLoc, plugin)

            setCamera(player, (camera as CraftEntity).handle)
            return MenuRig(
                player,
                camera,
                seat,
                clientCursor,
                clickCatcher,
                planeCenter,
                lookBeforeOpen,
                hideCustomHud(player)
            ).apply {
                hideInventory()
                hideEffects()
                showBackground()
            }
        }

        private fun setCamera(player: Player, entity: Entity) {
            (player as CraftPlayer).handle.connection.send(
                ClientboundSetCameraPacket(entity)
            )
        }


        private fun sendPosition(
            player: ServerPlayer,
            position: Vec3,
            look: Location
        ) {
            player.connection.teleport(
                PositionMoveRotation(
                    position,
                    Vec3.ZERO,
                    look.yaw,
                    look.pitch
                ), emptySet()
            )
        }
    }
}
