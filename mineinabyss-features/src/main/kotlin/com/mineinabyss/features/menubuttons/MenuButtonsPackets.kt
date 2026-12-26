package com.mineinabyss.features.menubuttons

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.idofront.nms.PacketListener
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap
import net.kyori.adventure.key.Key
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.HashedPatchMap
import net.minecraft.network.HashedStack
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket
import net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.inventory.InventoryMenu
import net.minecraft.world.item.Items
import org.bukkit.Bukkit
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

// The crafting grid stays empty on the server, buttons only exist in the packets the client receives
class MenuButtonsPackets(private val plugin: JavaPlugin, private val buttons: MenuButtons) {
    private class ClickState {
        // Swallowed clicks never reach Paper's packet limiter, so a flood collapses into one queued click at a time
        val queued = AtomicBoolean()
        var nextActionTick = 0
    }

    private val clicks = ConcurrentHashMap<UUID, ClickState>()

    fun register() {
        PacketListener.interceptClientbound(plugin, WRITE_KEY) { packet, player: Player? -> if (player == null) packet else buttons.rewrite(player, packet) }
        PacketListener.interceptServerbound(plugin, READ_KEY) { packet, player: Player? -> if (player == null) packet else read(player, packet) }
    }

    fun unregister() {
        listOf(WRITE_KEY, READ_KEY).forEach { PacketListener.unregisterListener(Key.key(plugin.name.lowercase(), it)) }
        clicks.clear()
    }

    fun forget(player: Player) {
        clicks.remove(player.uniqueId)
        buttons.forget(player)
    }

    private fun read(player: Player, packet: Packet<*>): Packet<*>? {
        // A handler still on a channel while the feature closes must not schedule on a disabled plugin
        if (!abyss.isEnabled || !buttons.isActive || !player.showsButtons()) return packet
        // Recipe book placement would fill the hidden grid with real items
        if (packet is ServerboundPlaceRecipePacket && packet.containerId == InventoryMenu.CONTAINER_ID) return null
        // Closing the inventory clears the result slot on the client
        if (packet is ServerboundContainerClosePacket && packet.containerId == InventoryMenu.CONTAINER_ID)
            abyss.launch { if (player.isOnline) buttons.resend(player) }
        if (packet !is ServerboundContainerClickPacket || packet.containerId() != InventoryMenu.CONTAINER_ID) return packet

        val slot = MenuButtonSlot.at(packet.slotNum().toInt()) ?: return packet.withButtonsMismatched()
        queueClick(player, slot, packet.containerInput(), isRightClick = packet.buttonNum().toInt() == 1)
        return null
    }

    private fun queueClick(player: Player, slot: MenuButtonSlot, input: ContainerInput, isRightClick: Boolean) {
        val state = clicks.computeIfAbsent(player.uniqueId) { ClickState() }
        if (state.queued.getAndSet(true)) return

        abyss.launch {
            state.queued.set(false)
            if (!player.isOnline) return@launch
            val tick = Bukkit.getCurrentTick()
            if (buttons.click(player, slot, input, isRightClick, runActions = tick >= state.nextActionTick))
                state.nextActionTick = tick + ACTION_COOLDOWN_TICKS
        }
    }

    // The server trusts the slots a click reports, a button reported as empty would match the real empty slot and never be sent again
    private fun ServerboundContainerClickPacket.withButtonsMismatched(): ServerboundContainerClickPacket {
        if (changedSlots().keys.none { MenuButtonSlot.at(it) != null }) return this
        val changed = Int2ObjectOpenHashMap(changedSlots())
        MenuButtonSlot.entries.forEach { if (changed.containsKey(it.menuSlot)) changed[it.menuSlot] = MISMATCH }

        return ServerboundContainerClickPacket(containerId(), stateId(), slotNum(), buttonNum(), containerInput(), changed, carriedItem())
    }

    private companion object {
        const val WRITE_KEY = "menu_buttons_write"
        const val READ_KEY = "menu_buttons_read"

        // Covers the second click of a double click, which arrives within a few ticks
        const val ACTION_COOLDOWN_TICKS = 5

        val MISMATCH = HashedStack.ActualItem(BuiltInRegistries.ITEM.wrapAsHolder(Items.BARRIER), 1, HashedPatchMap(emptyMap(), emptySet()))
    }
}
