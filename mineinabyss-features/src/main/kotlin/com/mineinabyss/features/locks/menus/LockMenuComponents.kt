package com.mineinabyss.features.locks.menus

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.mineinabyss.features.helpers.PackFonts
import com.mineinabyss.features.helpers.TitleItem
import com.mineinabyss.features.locks.LockMessages
import com.mineinabyss.features.locks.lockText
import com.mineinabyss.guiy.canvas.LocalGuiyOwner
import com.mineinabyss.guiy.components.Item
import com.mineinabyss.guiy.components.canvases.Chest
import com.mineinabyss.guiy.components.lists.*
import com.mineinabyss.guiy.interaction.ClickEvent
import com.mineinabyss.guiy.modifiers.click.clickable
import com.mineinabyss.guiy.navigation.LocalBackGestureDispatcher
import com.mineinabyss.guiy.navigation.NavHost
import com.mineinabyss.guiy.navigation.composable
import com.mineinabyss.guiy.navigation.rememberNavController
import io.papermc.paper.datacomponent.DataComponentTypes
import io.papermc.paper.datacomponent.item.CustomModelData
import io.papermc.paper.datacomponent.item.ItemLore
import me.dvyy.compose.mini.layout.modifiers.height
import me.dvyy.compose.mini.layout.modifiers.offset
import me.dvyy.compose.mini.layout.modifiers.size
import me.dvyy.compose.mini.modifier.Modifier
import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import net.kyori.adventure.text.Component
import org.bukkit.Color
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import java.util.*

internal const val MENU_ROWS = 6
internal const val GRID_COLUMNS = 8
internal const val SORT_COLUMN = 1
internal const val ADD_COLUMN = 3
internal const val ADD_WIDTH = 4
private const val CONFIRM_ROWS = 5
private const val TITLE_COLOR = "<#d9a066>"
private const val LABEL_COLOR = "#f2dcb0"
private const val TAB_COLOR = "#a8927a"
private const val DISABLED_TAB_COLOR = "#6e5f52"
private const val TAB_WIDTH = 4
private const val TAB_PIXELS = 71
private val TAB_X = intArrayOf(7, 79)
private const val SORT_X = 28
private const val ADD_X = 62
private const val REMOVE_X = 149

private const val CONFIRM_BACKGROUND = ":space_-8::guild_disband_or_leave_menu:"
private const val TITLE_AFTER_BACKGROUND = ":space_-168:"

private val SWITCH_MODEL = Key.key("mineinabyss:ui/mia_privating/switch")

internal object LockMenuSounds {
    val PAGE = uiSound("item.book.page_turn", 0.8f, 0.9f)
    val TOGGLE_ON = uiSound("block.copper_bulb.turn_on", 0.8f, 1.2f)
    val TOGGLE_OFF = uiSound("block.copper_bulb.turn_off", 0.8f, 1f)
    val DENIED = uiSound("block.dispenser.fail", 0.6f, 1.2f)
    val SWITCH_ROLE = uiSound("ui.cartography_table.take_result", 0.7f, 1.2f)
    val ADD_PLAYER = uiSound("item.book.put", 0.8f, 1.2f)
    val REMOVE_PLAYER = uiSound("entity.item_frame.remove_item", 0.8f, 1.1f)
    val CONFIRM_REMOVE = uiSound("block.chain.place", 0.8f, 0.8f)

    private fun uiSound(name: String, volume: Float, pitch: Float) = Sound.sound(Key.key(name), Sound.Source.UI, volume, pitch)
}

internal fun at(x: Int, y: Int) = Modifier.offset(x.dp, y.dp)

internal fun ItemStack.withLore(name: Component, vararg lore: Component?): ItemStack = apply {
    setData(DataComponentTypes.ITEM_NAME, name)
    setData(DataComponentTypes.LORE, ItemLore.lore(lore.filterNotNull()))
}

internal fun playerItem(id: UUID, name: Component, vararg lore: Component?): ItemStack =
    TitleItem.head(id, Component.empty(), isFlat = true).withLore(name, *lore)

internal fun lines(vararg lines: String): List<Component> = lines.map { lockText(it) }

@Composable
internal fun SlotButton(item: ItemStack, x: Int, y: Int, width: Int = 1, height: Int = 1, onClick: ClickEvent.() -> Unit) {
    Item(item, at(x, y).size(width.dp, height.dp).clickable(onClick))
}

/**
 * @param label drawn on the row, at most 36 px wide in the label font
 * @param on null when the selected locks disagree
 * @param onClick returns false if the rule could not change
 */
internal class Rule(val icon: Material, val label: String, val name: String, val lore: List<Component?>, val on: Boolean?, val onClick: () -> Boolean)

internal enum class EditorTab { ACCESS, RULES }

@Stable
internal class EditorState(val scroll: ScrollableState) {
    var tab by mutableStateOf(EditorTab.ACCESS)
    var sort by mutableStateOf(AccessSort.ROLE)
}

@Composable
internal fun rememberEditorState(): EditorState {
    val scroll = rememberScrollableState(ScrollDirection.VERTICAL)
    return remember(scroll) { EditorState(scroll) }
}

private enum class SwitchState(val position: Float, val track: Int, val knob: Int) {
    OFF(0f, 0x2A0F22, 0x7A4A40),
    ON(1f, 0x3F7A2E, 0x6FC24A),
    MIXED(2f, 0x7A6420, 0xE8C63A),
}

internal fun modelItem(model: Key, data: CustomModelData.Builder): ItemStack = ItemStack.of(Material.PAPER).apply {
    setData(DataComponentTypes.ITEM_MODEL, model)
    setData(DataComponentTypes.CUSTOM_MODEL_DATA, data.build())
}

private fun switchItem(on: Boolean?): ItemStack {
    val state = when (on) {
        true -> SwitchState.ON
        false -> SwitchState.OFF
        null -> SwitchState.MIXED
    }
    return modelItem(SWITCH_MODEL, CustomModelData.customModelData().addFloat(state.position).addColors(listOf(Color.fromRGB(state.track), Color.fromRGB(state.knob))))
}

@Composable
private fun RuleRow(index: Int, rule: Rule) {
    val state = when (rule.on) {
        true -> "<green>Enabled"
        false -> "<red>Disabled"
        null -> "<yellow>Mixed, click to enable on all"
    }
    val name = lockText(rule.name)
    val lore = (rule.lore + lockText(state)).toTypedArray()
    val (x, y) = EntryGrid.position(index)
    val click: ClickEvent.() -> Unit = {
        val sound = when {
            !rule.onClick() -> LockMenuSounds.DENIED
            rule.on == true -> LockMenuSounds.TOGGLE_OFF
            else -> LockMenuSounds.TOGGLE_ON
        }
        whoClicked.playSound(sound)
    }
    SlotButton(ItemStack.of(rule.icon).withLore(name, *lore), x, y, onClick = click)
    SlotButton(TitleItem.of(name, *lore.filterNotNull().toTypedArray()), x + 1, y, width = EntryGrid.WIDTH - 2, onClick = click)
    SlotButton(switchItem(rule.on).withLore(name, *lore), x + EntryGrid.WIDTH - 1, y, onClick = click)
}

internal enum class LabelFont(val id: String) {
    TAB("lock_tab"),
    INACTIVE_TAB("lock_tab_inactive"),
    LABEL("lock_label");

    fun key(row: Int) = Key.key("mineinabyss", "${id}_$row")

    fun width(text: String, row: Int) = PackFonts.width(key(row), text)
}

// A glyph advances the title by its width plus one, the spaces in between move to where the next one starts
internal class MenuTitle {
    private val text = StringBuilder()
    private var x = TITLE_ORIGIN

    fun glyph(id: String, at: Int, width: Int, color: String? = null) {
        moveTo(at)
        text.append(if (color == null) ":$id:" else "<color:$color>:$id|c:</color>")
        x = at + width + 1
    }

    fun label(label: String, at: Int, row: Int, font: LabelFont, color: String = LABEL_COLOR) {
        moveTo(at)
        text.append("<color:$color><font:${font.key(row).asString()}>$label</font></color>")
        x = at + font.width(label, row) + 1
    }

    fun centered(label: String, left: Int, width: Int, row: Int, font: LabelFont, color: String = LABEL_COLOR) =
        label(label, left + (width - font.width(label, row)) / 2, row, font, color)

    fun build(title: String): String {
        moveTo(TITLE_TEXT)
        return text.append("$TITLE_COLOR<font:mineinabyss:lock_title>").append(title).append("</font>").toString()
    }

    private fun moveTo(at: Int) {
        if (at != x) text.append(":space_${at - x}:")
        x = at
    }

    private companion object {
        const val TITLE_ORIGIN = 8
        const val TITLE_TEXT = 11
    }
}

internal fun slotX(column: Int) = 7 + 18 * column

internal object EntryGrid {
    const val COLUMNS = 2
    const val WIDTH = 4
    const val ROWS = 4

    /** Slot column and row of the entry at [index], counted from the first one on screen */
    fun position(index: Int) = (index % COLUMNS) * WIDTH to 1 + index / COLUMNS
}

// The row glyphs come one per row, Emojy skips a second glyph of the same texture in one font
internal fun MenuTitle.entryBackground(column: Int, row: Int) = glyph("lock_rule_row_$row", slotX(column), 18 * EntryGrid.WIDTH - 1)

@Composable
internal fun EditorChest(
    title: String,
    rules: List<Rule>,
    access: AccessList,
    remove: ItemStack? = null,
    onRemove: () -> Unit = {},
) {
    val owner = LocalGuiyOwner.current
    val state = access.state
    val shown = if (rules.isEmpty()) EditorTab.ACCESS else state.tab
    val entries = access.rememberEntries()
    val menuTitle = MenuTitle().apply {
        // The frame, the tabs and the scroll track are baked into one background per tab state
        val background = when {
            shown == EditorTab.RULES -> "lock_background_rules"
            rules.isEmpty() -> "lock_background_access_only"
            else -> "lock_background_access"
        }
        glyph(background, 0, 176)
        val rulesColor = if (rules.isEmpty()) DISABLED_TAB_COLOR else TAB_COLOR
        if (shown == EditorTab.ACCESS) centered("Access", TAB_X[0], TAB_PIXELS, 0, LabelFont.TAB)
        else centered("Access", TAB_X[0], TAB_PIXELS, 0, LabelFont.INACTIVE_TAB, TAB_COLOR)
        if (shown == EditorTab.RULES) centered("Rules", TAB_X[1], TAB_PIXELS, 0, LabelFont.TAB)
        else centered("Rules", TAB_X[1], TAB_PIXELS, 0, LabelFont.INACTIVE_TAB, rulesColor)
        when (shown) {
            EditorTab.ACCESS -> listRows(entries, state.scroll.page)
            EditorTab.RULES -> rules.forEachIndexed { index, rule ->
                val (column, row) = EntryGrid.position(index)
                entryBackground(column, row)
                label(rule.label, slotX(column) + 18, row, LabelFont.LABEL)
            }
        }
        if (shown == EditorTab.ACCESS) {
            glyph("lock_button_frame", SORT_X, 20)
            glyph("lock_add_button", ADD_X, 18 * ADD_WIDTH)
        }
        if (remove != null) glyph("lock_remove_button", REMOVE_X, 20)
    }.build(title)
    Chest(menuTitle, Modifier.height(MENU_ROWS.dp)) {
        SlotButton(TitleItem.of("<gold>Access"), 0, 0, width = TAB_WIDTH) {
            whoClicked.playSound(LockMenuSounds.PAGE)
            state.tab = EditorTab.ACCESS
        }
        SlotButton(TitleItem.of(if (rules.isEmpty()) "<gray>No rules here" else "<gold>Rules"), TAB_WIDTH, 0, width = TAB_WIDTH + 1) {
            whoClicked.playSound(if (rules.isEmpty()) LockMenuSounds.DENIED else LockMenuSounds.PAGE)
            if (rules.isNotEmpty()) state.tab = EditorTab.RULES
        }
        SlotButton(TitleItem.of("<red><b>Close"), 0, MENU_ROWS - 1) { owner.exit() }
        when (shown) {
            EditorTab.ACCESS -> AccessEditor(access, entries)
            EditorTab.RULES -> rules.forEachIndexed { index, rule -> RuleRow(index, rule) }
        }
        if (remove != null) SlotButton(remove, GRID_COLUMNS, MENU_ROWS - 1) {
            whoClicked.playSound(LockMenuSounds.PAGE)
            onRemove()
        }
    }
}

internal sealed interface EditorRoute {
    data object Main : EditorRoute
    data object AddPlayer : EditorRoute
    data object ConfirmRemove : EditorRoute
}

@Composable
internal fun EditorNavHost(
    messages: LockMessages,
    player: Player,
    target: EntryTarget,
    reopen: () -> Unit,
    confirmRemove: @Composable () -> Unit = {},
    main: @Composable (state: EditorState, navigate: (EditorRoute) -> Unit) -> Unit,
) {
    val nav = rememberNavController()
    // Kept out here so the list, tab and sort stay where they were across a visit to another screen
    val state = rememberEditorState()
    NavHost<EditorRoute>(nav, startDestination = EditorRoute.Main) {
        composable<EditorRoute.Main> { main(state, nav::navigate) }
        composable<EditorRoute.AddPlayer> { AddPlayerMenu(messages, player, target, reopen) }
        composable<EditorRoute.ConfirmRemove> { confirmRemove() }
    }
}

@Composable
internal fun ConfirmMenu(confirm: ItemStack, onConfirm: () -> Unit) {
    val back = LocalBackGestureDispatcher.current
    Chest(CONFIRM_BACKGROUND + TITLE_AFTER_BACKGROUND + TITLE_COLOR + "Remove?", Modifier.height(CONFIRM_ROWS.dp)) {
        SlotButton(confirm, 1, 1, width = 3, height = 3) {
            whoClicked.playSound(LockMenuSounds.CONFIRM_REMOVE)
            onConfirm()
        }
        SlotButton(TitleItem.of("<red><b>Cancel"), 5, 1, width = 3, height = 3) {
            whoClicked.playSound(LockMenuSounds.PAGE)
            back.onBack()
        }
    }
}

