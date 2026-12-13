package com.mineinabyss.features.locks.menus

import androidx.compose.runtime.*
import com.mineinabyss.components.editPlayerData
import com.mineinabyss.components.locks.LockToggle
import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.features.guilds.extensions.GuildMembershipCache
import com.mineinabyss.features.helpers.TitleItem
import com.mineinabyss.features.helpers.playerName
import com.mineinabyss.features.locks.*
import com.mineinabyss.guiy.canvas.LocalGuiyOwner
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder.unparsed
import org.bukkit.Material
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer
import org.bukkit.entity.ItemDisplay
import org.bukkit.entity.Player

private class ToggleText(val icon: Material, val label: String, val name: String, vararg val lore: String)

private val LockToggle.text
    get() = when (this) {
        LockToggle.ITEM_INPUT -> ToggleText(
            Material.HOPPER, "Input", "<gold>Item input",
            "<gray>Hoppers, droppers, hopper minecarts", "<gray>and crafters can put items in,", "<gray>a hopper can pick items up",
        )
        LockToggle.ITEM_OUTPUT -> ToggleText(
            Material.DROPPER, "Output", "<gold>Item output",
            "<gray>Hoppers and hopper minecarts", "<gray>can take items out, a hopper", "<gray>can push its own items on",
        )
        LockToggle.REDSTONE -> ToggleText(Material.REDSTONE, "Redstone", "<gold>Redstone", "<gray>Redstone can fire, activate", "<gray>or switch off this block")
        LockToggle.COMPARATOR -> ToggleText(Material.COMPARATOR, "Compare", "<gold>Comparator readout", "<gray>Comparators can read", "<gray>how full this is")
    }

private val LockHolder.title: String
    get() = when (this) {
        is BlockLockHolder -> "<lang:${primary.translationKey()}>"
        is EntityLockHolder -> (entity as? ItemDisplay)?.itemStack?.takeUnless { it.isEmpty }
            ?.let { MiniMessage.miniMessage().escapeTags(PlainTextComponentSerializer.plainText().serialize(it.effectiveName())) }
            ?: "<lang:${entity.type.translationKey()}>"
    }

private val GUILD_ICON = Material.WHITE_BANNER
private val PUBLIC_ICON = Material.OAK_DOOR

@Composable
internal fun LockMenu(locks: LocksModule, player: Player, holders: List<LockHolder>) {
    val owner = LocalGuiyOwner.current
    val selection = remember { LockSelection(locks, player, holders) }
    if (selection.isEmpty) {
        LaunchedEffect(Unit) { owner.exit() }
        return
    }
    val total = selection.total
    val removeName = if (total > 1) lockText("<red><b>Remove <count> locks", unparsed("count", "$total")) else lockText("<red><b>Remove lock")
    val returned = lockText(if (total > 1) "<gray>The lock items go back to you" else "<gray>The lock item goes back to you")
    EditorNavHost(
        locks.messages, player, selection,
        reopen = { locks.openMenu(player, selection.holders) },
        confirmRemove = {
            ConfirmMenu(TitleItem.of(removeName, returned)) {
                selection.holders.filter(player::canManage).forEach { locks.removeLock(it, player) }
                owner.exit()
            }
        },
    ) { state, navigate ->
        val data = selection.data
        val rules = remember(data) { lockRules(locks, player, selection) }
        val leading = remember(data) { ownerEntry(locks, player, selection) }
        EditorChest(
            if (total > 1) "$total locks" else "${selection.holders.first().title} lock", rules,
            AccessList(selection, state, leading) { navigate(EditorRoute.AddPlayer) },
            remove = TitleItem.of(removeName, returned),
            onRemove = { navigate(EditorRoute.ConfirmRemove) },
        )
    }
}

private fun lockRules(locks: LocksModule, player: Player, selection: LockSelection): List<Rule> {
    val publicUse = selection.state { holder, lock -> locks.lockables.isPublicUse(lock, holder) }
    val public = Rule(PUBLIC_ICON, "Public", "<gold>Public use", lines("<gray>Anyone can use it,", "<gray>only trusted players break it"), publicUse) {
        selection.edit { it.copy(publicUse = publicUse != true) }
        true
    }
    return listOf(public, guildRule(locks, player, selection)) + selection.toggles.sorted().map { toggle ->
        val text = toggle.text
        Rule(text.icon, text.label, text.name, lines(*text.lore), selection.state(toggle)) {
            selection.toggle(toggle)
            true
        }
    }
}

private fun ownerEntry(locks: LocksModule, player: Player, selection: LockSelection): Leading? {
    val owners = selection.data.map { it.owner }.distinct()
    val owner = owners.singleOrNull()
    val role = if (owner != null) "Owner" else "Owners"
    if (selection.total == 1) {
        return owner?.let { Leading(playerItem(it, lockText("<gold><owner>", unparsed("owner", playerName(it))), lockText("<gray>Owner")), role) }
    }
    val ownerText = owner?.let { lockText("<gray>Owner: <yellow><owner>", unparsed("owner", playerName(it))) }
        ?: lockText("<gray><count> different owners", countTags(owners.size))
    val item = locks.createLockItem(player.world)?.apply { amount = selection.total.coerceIn(1, maxStackSize) }?.withLore(
        lockText("<gold><b><count> locks selected", unparsed("count", "${selection.total}")),
        ownerText,
        *lines("<gray>Changes here apply", "<gray>to every selected lock").toTypedArray(),
    ) ?: return null
    return Leading(item, role)
}

private fun guildRule(locks: LocksModule, player: Player, selection: LockSelection): Rule {
    val guildIds = selection.data.mapNotNullTo(mutableSetOf()) { it.ownerGuildId() }
    val guildName = guildIds.singleOrNull()?.let(GuildMembershipCache::name)
    val guild = when {
        guildName != null -> lockText("<gray>Guild: <yellow><name>", unparsed("name", guildName))
        guildIds.size > 1 -> lockText("<gray>Several guilds")
        else -> null
    }
    val lore = listOf(guild) + lines("<gray>Members open, stewards break,", "<gray>captains manage")
    return Rule(GUILD_ICON, "Guild", "<gold>Guild access", lore, selection.state { _, lock -> lock.guildEnabled }) {
        selection.toggleGuild().also { if (!it) locks.messages.error(player, locks.messages.ownerNoGuild) }
    }
}

@Composable
internal fun LockSettingsMenu(locks: LocksModule, player: Player) {
    val template = remember { TemplateTarget(player) }
    val leading = remember {
        val info = playerItem(
            player.uniqueId, lockText("<gold><b>My lock settings"),
            *lines("<gray>New locks start with these", "<gray>players and rules", "<gray>Existing locks are not changed").toTypedArray(),
        )
        Leading(info, "You")
    }
    EditorNavHost(locks.messages, player, template, reopen = { locks.openSettings(player) }) { state, navigate ->
        EditorChest(
            "Defaults", listOf(guildDefaultRule(player)),
            AccessList(template, state, leading) { navigate(EditorRoute.AddPlayer) },
        )
    }
}

@Composable
private fun guildDefaultRule(player: Player): Rule {
    var on by remember { mutableStateOf(player.playerDataOrNull?.lockData?.lockGuildByDefault == true) }
    return Rule(GUILD_ICON, "Guild", "<gold>Guild access by default", lines("<gray>New locks let your guild in"), on) {
        on = player.editPlayerData { (!lockData.lockGuildByDefault).also { lockData.lockGuildByDefault = it } }
        true
    }
}
