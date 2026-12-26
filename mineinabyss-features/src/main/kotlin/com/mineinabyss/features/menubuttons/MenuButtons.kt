package com.mineinabyss.features.menubuttons

import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.TitleItem
import com.mineinabyss.features.helpers.actionContext
import com.mineinabyss.features.helpers.loading.gearyYaml
import com.mineinabyss.features.helpers.runIn
import com.mineinabyss.idofront.config.WriteMode
import com.mineinabyss.idofront.config.config
import com.mineinabyss.idofront.nms.aliases.toNMS
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.inventory.InventoryMenu
import net.minecraft.world.item.ItemStack
import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.craftbukkit.inventory.CraftItemStack
import org.bukkit.entity.Player
import java.nio.file.Path
import kotlin.io.path.exists

class MenuButtons(private val path: Path) {
    private var buttons: Map<MenuButtonSlot, MenuButton> = emptyMap()
    @Volatile private var items: Map<Int, ItemStack> = emptyMap()

    val count get() = buttons.size
    val isActive get() = items.isNotEmpty()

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
        rebuildItems()
        Bukkit.getOnlinePlayers().forEach(::resend)
    }

    fun clear() {
        buttons = emptyMap()
        items = emptyMap()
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
        rebuildItems()
        player.toNMS().inventoryMenu.sendAllDataToRemote()
    }

    fun rewrite(player: Player, packet: Packet<*>): Packet<*> {
        val items = items.takeIf { it.isNotEmpty() && player.showsButtons() } ?: return packet
        return when (packet) {
            is ClientboundContainerSetContentPacket if packet.containerId() == InventoryMenu.CONTAINER_ID ->
                ClientboundContainerSetContentPacket(packet.containerId(), packet.stateId(), packet.items().mapIndexed { slot, item -> items[slot] ?: item }, packet.carriedItem())
            is ClientboundContainerSetSlotPacket if packet.containerId == InventoryMenu.CONTAINER_ID ->
                items[packet.slot]?.let { ClientboundContainerSetSlotPacket(packet.containerId, packet.stateId, packet.slot, it) } ?: packet
            else -> packet
        }
    }

    private fun rebuildItems() {
        if (buttons.isEmpty()) {
            items = emptyMap()
            return
        }

        val blank = CraftItemStack.asNMSCopy(TitleItem.transparentItem)
        items = MenuButtonSlot.entries.associate { slot ->
            slot.menuSlot to (buttons[slot]?.let { CraftItemStack.asNMSCopy(it.item.toItemStack()) } ?: blank)
        }
    }
}

fun Player.showsButtons() = gameMode == GameMode.SURVIVAL
