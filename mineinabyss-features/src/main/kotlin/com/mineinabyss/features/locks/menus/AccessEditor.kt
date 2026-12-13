package com.mineinabyss.features.locks.menus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.mineinabyss.components.locks.LockRole
import com.mineinabyss.features.helpers.TitleItem
import com.mineinabyss.features.helpers.playerName
import com.mineinabyss.features.locks.lockText
import com.mineinabyss.guiy.components.Item
import com.mineinabyss.guiy.components.lists.VerticalScrollbarTrack
import com.mineinabyss.guiy.components.lists.VerticalScrollingGrid
import com.mineinabyss.guiy.modifiers.click.clickable
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import me.dvyy.compose.mini.modifier.Modifier
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import org.bukkit.inventory.ItemStack

private const val ROLE_PIXELS = 34
private const val REMOVE_COLOR = "#e05a4a"

private val SORT_MODEL = Key.key("mineinabyss:ui/mia_privating/sort")
private val SCROLLBAR_MODEL = Key.key("mineinabyss:ui/mia_privating/scrollbar")

/** @param role shown on the leading entry's role button, which cannot be clicked or removed */
internal class Leading(val item: ItemStack, val role: String)

internal class AccessList(
    val target: EntryTarget,
    val state: EditorState,
    val leading: Leading? = null,
    val onAddPlayer: () -> Unit,
)

/** @param icon custom model data float picking the icon in the lock_sort item model */
internal enum class AccessSort(val label: String, val icon: Float) {
    ROLE("role", 0f),
    NAME("name", 1f);

    val next get() = entries[(ordinal + 1) % entries.size]

    fun sort(players: List<EntryView>): List<EntryView> {
        val names = players.associate { it.id to playerName(it.id).lowercase() }
        val byName = compareBy<EntryView> { names.getValue(it.id) }

        return when (this) {
            ROLE -> players.sortedWith(compareBy<EntryView> { roleOrder(it.roles.singleOrNull()) }.then(byName))
            NAME -> players.sortedWith(byName)
        }
    }

    private fun roleOrder(role: LockRole?) = when (role) {
        LockRole.BREAK -> 0
        LockRole.ACCESS -> 1
        null -> 2
    }
}

private enum class RoleLook(val label: String, val color: String) {
    OPEN("Open", "#8fe060"),
    BREAK("Break", "#ff8a50"),
    MIXED("Mixed", "#ffe066"),
    OWNER("Owner", "#7fb8ff"),
}

internal class AccessEntry(
    val head: ItemStack,
    val role: String,
    val color: String,
    val tooltip: List<Component?>,
    val onSwitch: (() -> Unit)?,
    val onRemove: (() -> Unit)?,
)

@Composable
internal fun AccessList.rememberEntries(): List<AccessEntry> {
    val players = target.entries
    val sort = state.sort
    return remember(players, sort, leading) { entries(sort.sort(players)) }
}

private fun AccessList.entries(players: List<EntryView>): List<AccessEntry> {
    val leadingEntry = leading?.let {
        AccessEntry(it.item, it.role, RoleLook.OWNER.color, listOf(), null, null)
    }
    return listOfNotNull(leadingEntry) + players.map { entry ->
        val role = entry.roles.singleOrNull()
        val (look, roleText) = when (role) {
            LockRole.ACCESS -> RoleLook.OPEN to lockText("<green>Open")
            LockRole.BREAK -> RoleLook.BREAK to lockText("<gold>Open and break")
            null -> RoleLook.MIXED to lockText("<yellow>Mixed roles")
        }
        val bulkCount = if (target.total > 1) {
            lockText("<gray>On <present> of <total> locks", unparsed("present", "${entry.presentIn}"), unparsed("total", "${target.total}"))
        } else null

        val name = lockText("<gold><player>", unparsed("player", playerName(entry.id)))
        val tooltip = listOf(lockText("<gray>Role: <role>", Placeholder.component("role", roleText)), bulkCount)

        AccessEntry(
            playerItem(entry.id, name, *tooltip.toTypedArray()),
            look.label, look.color, tooltip,
            onSwitch = { target.setRole(entry.id, if (role == LockRole.BREAK) LockRole.ACCESS else LockRole.BREAK) },
            onRemove = { target.remove(entry.id) },
        )
    }
}

internal fun MenuTitle.listRows(entries: List<AccessEntry>, page: Int) {
    entries.drop(page * EntryGrid.COLUMNS).take(EntryGrid.COLUMNS * EntryGrid.ROWS).forEachIndexed { index, entry ->
        val (column, row) = EntryGrid.position(index)
        val x = slotX(column)
        entryBackground(column, row)
        glyph("lock_role_button_$row", x + 19, ROLE_PIXELS, entry.color)
        centered(entry.role, x + 19, ROLE_PIXELS, row, LabelFont.LABEL)
        if (entry.onRemove != null) centered("X", slotX(column + 3), 18, row, LabelFont.LABEL, REMOVE_COLOR)
    }
}

private class Cell(val entry: AccessEntry, val part: Int)

@Composable
internal fun AccessEditor(access: AccessList, entries: List<AccessEntry>) {
    // Every entry is four cells, so the scrolling grid pages through whole rows of two entries
    val cells = remember(entries) { entries.flatMap { entry -> (0 until EntryGrid.WIDTH).map { Cell(entry, it) } } }
    val scroll = access.state.scroll
    VerticalScrollingGrid(cells, GRID_COLUMNS, EntryGrid.ROWS, at(0, 1), scroll) { ListCell(it) }
    VerticalScrollbarTrack(scroll, EntryGrid.ROWS, SCROLLBAR_MODEL, at(GRID_COLUMNS, 1)) { first, last, rows -> "<gray>Rows $first-$last of $rows" }
    SortButton(access.state)
    SlotButton(TitleItem.of("<green><b>Add player", "<gray>Online players and", "<gray>your guild members"), ADD_COLUMN, MENU_ROWS - 1, width = ADD_WIDTH) {
        whoClicked.playSound(LockMenuSounds.PAGE)
        access.onAddPlayer()
    }
}

@Composable
private fun SortButton(state: EditorState) {
    val current = state.sort
    val item = modelItem(SORT_MODEL, CustomModelData.customModelData().addFloat(current.icon)).withLore(
        lockText("<gold>Sorted by <mode>", unparsed("mode", current.label)),
        lockText("<yellow>Click <gray>to sort by <mode>", unparsed("mode", current.next.label)),
    )
    SlotButton(item, SORT_COLUMN, MENU_ROWS - 1) {
        whoClicked.playSound(LockMenuSounds.PAGE)
        state.sort = current.next
    }
}

private fun clickWith(sound: Sound, action: (() -> Unit)?) =
    if (action == null) Modifier else Modifier.clickable {
        whoClicked.playSound(sound)
        action()
    }

@Composable
private fun ListCell(cell: Cell) {
    val entry = cell.entry
    val name = entry.head.getData(DataComponentTypes.ITEM_NAME) ?: Component.empty()
    when (cell.part) {
        0 -> Item(entry.head)
        1, 2 -> {
            val hint = if (entry.onSwitch != null) lockText("<yellow>Click <gray>to switch role") else null
            Item(TitleItem.of(name, *(entry.tooltip + hint).filterNotNull().toTypedArray()), clickWith(LockMenuSounds.SWITCH_ROLE, entry.onSwitch))
        }
        else -> {
            val hint = lockText(if (entry.onRemove != null) "<yellow>Click <gray>to remove" else "<gray>Can't be removed")
            Item(TitleItem.of(name, hint), clickWith(LockMenuSounds.REMOVE_PLAYER, entry.onRemove))
        }
    }
}
