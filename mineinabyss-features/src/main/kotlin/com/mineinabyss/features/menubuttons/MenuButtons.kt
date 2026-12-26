package com.mineinabyss.features.menubuttons

import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.TitleItem
import com.mineinabyss.features.helpers.actionContext
import com.mineinabyss.features.helpers.loaded
import com.mineinabyss.features.helpers.loading.gearyYaml
import com.mineinabyss.features.helpers.runIn
import com.mineinabyss.features.whistle.WhistleFeature
import com.mineinabyss.features.whistle.WhistlesModule
import com.mineinabyss.idofront.config.WriteMode
import com.mineinabyss.idofront.config.config
import com.mineinabyss.idofront.nms.aliases.toNMS
import net.minecraft.core.component.DataComponents
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.inventory.InventoryMenu
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.CustomData
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Player
import java.nio.file.Path
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.exists

class MenuButtons(private val path: Path) {
    @Volatile private var buttons: Map<MenuButtonSlot, MenuButton> = emptyMap()
    private val items = ConcurrentHashMap<UUID, Map<Int, ItemStack>>()

    val count get() = buttons.size
    val isActive get() = buttons.isNotEmpty()

    fun reload(): Boolean {
        // Built per read since Geary replaces its serializers module whenever prefabs add to it
        val loaded = runCatching {
            if (!path.exists()) MenuButtonsConfig()
            else config<MenuButtonsConfig> { format = gearyYaml(); writeBack = WriteMode.NEVER }.single(path).read()
        }.getOrElse {
            abyss.logger.e("Could not load menu buttons from $path: ${it.message}")
            return false
        }
        buttons = loaded.buttons
        refresh()
        return true
    }

    fun refresh() {
        Bukkit.getOnlinePlayers().forEach(::resend)
    }

    fun clear() {
        buttons = emptyMap()
        items.clear()
    }

    fun forget(player: Player) {
        items.remove(player.uniqueId)
    }

    // The client already moved items around as if the click went through, so its whole inventory gets corrected first
    fun click(player: Player, slot: MenuButtonSlot, input: ContainerInput, isRightClick: Boolean, runActions: Boolean): Boolean {
        val nmsPlayer = player.toNMS()
        resend(player)
        if (!runActions || !player.showsButtons()) return false
        if (input != ContainerInput.PICKUP && input != ContainerInput.QUICK_MOVE) return false
        if (nmsPlayer.containerMenu !== nmsPlayer.inventoryMenu || !nmsPlayer.inventoryMenu.carried.isEmpty) return false
        val button = buttons[slot] ?: return false
        val actions = button.rightClickActions?.takeIf { isRightClick } ?: button.actions ?: return false

        actions.runIn(actionContext(player))
        return true
    }

    // Single prefab reloads give no signal, rebuilding on every resend picks them up the next time the inventory syncs
    fun resend(player: Player) {
        items[player.uniqueId] = buildItems(player)
        player.toNMS().inventoryMenu.sendAllDataToRemote()
    }

    fun rewrite(player: Player, packet: Packet<*>): Packet<*> {
        val items = items[player.uniqueId]?.takeIf { it.isNotEmpty() && player.showsButtons() } ?: return packet
        return when (packet) {
            is ClientboundContainerSetContentPacket if packet.containerId() == InventoryMenu.CONTAINER_ID ->
                ClientboundContainerSetContentPacket(packet.containerId(), packet.stateId(), packet.items().mapIndexed { slot, item -> items[slot] ?: item }, packet.carriedItem())
            is ClientboundContainerSetSlotPacket if packet.containerId == InventoryMenu.CONTAINER_ID ->
                items[packet.slot]?.let { ClientboundContainerSetSlotPacket(packet.containerId, packet.stateId, packet.slot, it) } ?: packet
            else -> packet
        }
    }

    private fun buildItems(player: Player): Map<Int, ItemStack> {
        if (buttons.isEmpty()) return emptyMap()

        val whistles = loaded<WhistlesModule>(WhistleFeature)
        return MenuButtonSlot.entries.associate { slot ->
            val item = buttons[slot]?.item?.toItemStack() ?: TitleItem.transparentItem
            val whistle = whistles?.takeIf { it.isWhistle(item, player.world) }?.slotItem(player)
            slot.menuSlot to CraftItemStack.asNMSCopy(whistle ?: item).apply { lockSlot() }
        }
    }
}

// The addon mod leaves these in their slot instead of showing them on the cursor until the server corrects it
private fun ItemStack.lockSlot() = CustomData.update(DataComponents.CUSTOM_DATA, this) { it.putBoolean("mineinabyss:slot_locked", true) }

fun Player.showsButtons() = gameMode == GameMode.SURVIVAL
