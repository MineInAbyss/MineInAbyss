package com.mineinabyss.features.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.ARMOR_SLOTS
import com.mineinabyss.features.helpers.HAND_SLOTS
import com.mineinabyss.features.helpers.TitleItem
import com.mineinabyss.features.helpers.hidden
import com.mineinabyss.idofront.nms.aliases.toNMS
import io.netty.channel.ChannelDuplexHandler
import io.netty.channel.ChannelHandlerContext
import io.netty.channel.ChannelPromise
import net.minecraft.network.protocol.common.ClientboundPostEffectsPacket
import net.minecraft.network.protocol.common.ServerboundPongPacket
import net.minecraft.network.protocol.game.*
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action
import net.minecraft.world.item.ItemStack
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Player

/** Clicks hit the player itself through the camera entity, which vanilla kicks for */
class OverlayPacketHandler(private val player: Player) : ChannelDuplexHandler() {
    private val entityId = player.entityId
    private val inventoryId = player.toNMS().inventoryMenu.containerId
    private val hiddenItem = CraftItemStack.asNMSCopy(TitleItem.transparentItem)
    private var slot = player.inventory.heldItemSlot
    private val session get() = Overlays.session(player)
    private val cursor get() = session?.cursor

    override fun channelRead(ctx: ChannelHandlerContext, msg: Any) {
        // A handler left behind by a reload must not schedule on a disabled plugin
        if (!abyss.isEnabled) return super.channelRead(ctx, msg)
        when (msg) {
            // The mouse wheel only reaches the server as hotbar slot changes
            is ServerboundSetCarriedItemPacket -> {
                val notches = (msg.slot - slot + 4).mod(9) - 4
                slot = msg.slot
                if (notches != 0) sync { Overlays.scroll(player, notches.coerceIn(-1, 1)) }
                return
            }
            // Riding a horse makes the client ask the server for its inventory instead of opening one
            is ServerboundPlayerCommandPacket -> if (msg.action == ServerboundPlayerCommandPacket.Action.OPEN_INVENTORY) return sync { Overlays.close(player) }
            is ServerboundInteractPacket, is ServerboundAttackPacket, is ServerboundPunchPacket -> return sync { Overlays.click(player) }
            is ServerboundPlayerActionPacket -> if (msg.action == Action.DROP_ITEM || msg.action == Action.DROP_ALL_ITEMS) return
            is ServerboundClientCommandPacket -> if (msg.action == ServerboundClientCommandPacket.Action.PERFORM_RESPAWN) {
                cursor?.respawn()
                return
            }
            is ServerboundSeenAdvancementsPacket -> if (msg.action == ServerboundSeenAdvancementsPacket.Action.OPENED_TAB) cursor?.openedAdvancements()
            is ServerboundClientTickEndPacket -> cursor?.ticked()
            is ServerboundPongPacket -> if (cursor?.pong(msg.id) == true) return
            is ServerboundMovePlayerPacket -> if (msg.hasRotation()) {
                runCatching { cursor?.look(msg.getYRot(0f), msg.getXRot(0f)) }
                    .onFailure { abyss.logger.w("Overlay look failed for ${player.name}: $it") }
            }
        }
        super.channelRead(ctx, msg)
    }

    override fun write(ctx: ChannelHandlerContext, msg: Any, promise: ChannelPromise) {
        if (!abyss.isEnabled) return super.write(ctx, msg, promise)
        when {
            coversPage(msg) -> promise.trySuccess()
            msg is ClientboundSetEntityDataPacket && msg.id == entityId -> super.write(ctx, msg.hidden(), promise)
            else -> super.write(ctx, msg, promise)
        }
    }

    /** Dropped while open, close sends the current state of all of these but the ride */
    private fun coversPage(msg: Any) = when (msg) {
        // Would take the client off its own horse
        is ClientboundSetPassengersPacket -> msg.vehicle == session?.camera?.entityId
        is ClientboundPostEffectsPacket -> msg.postEffects.singleOrNull() != session?.shownEffect
        is ClientboundUpdateMobEffectPacket -> msg.entityId == entityId
        is ClientboundContainerSetContentPacket -> msg.containerId == inventoryId
        is ClientboundContainerSetSlotPacket -> msg.containerId == inventoryId && (msg.slot in HAND_SLOTS || msg.slot in ARMOR_SLOTS) && !ItemStack.matches(msg.item, hiddenItem)
        is ClientboundSetPlayerInventoryPacket -> true
        else -> false
    }

    private fun sync(block: () -> Unit) {
        runCatching { abyss.launch { block() } }
            .onFailure { abyss.logger.w("Overlay packet task failed for ${player.name}: $it") }
    }

    companion object {
        private const val NAME = "mia_overlay"

        private fun pipeline(player: Player) = player.toNMS().connection.connection.channel.pipeline()

        fun install(player: Player) {
            uninstall(player)
            pipeline(player).addBefore("packet_handler", NAME, OverlayPacketHandler(player))
        }

        fun uninstall(player: Player) {
            pipeline(player).run { if (get(NAME) != null) remove(NAME) }
        }
    }
}
