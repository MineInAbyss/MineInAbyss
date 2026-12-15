package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.features.guidebook.config.GuideAction
import com.mineinabyss.features.guidebook.config.GuideAction.Toggle.Setting
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.ProfileBlock
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.helpers.cachedLuckpermGroups
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.patreons.patreonTier
import com.mineinabyss.features.playerprofile.displayRanks
import com.mineinabyss.features.playerprofile.sortedRanks
import com.mineinabyss.idofront.textcomponents.miniMsg
import com.mineinabyss.idofront.time.ticks
import net.kyori.adventure.text.minimessage.MiniMessage
import org.bukkit.Statistic
import org.bukkit.entity.Player

class ProfilePage(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    val page = OverlayPage("profile") { ctx ->
        val values = profileValues(ctx)
        val leftW = (l.leftW - l.columnGap) / 2
        val rightW = (l.rightW - l.columnGap) / 2
        chrome(ctx, Tab.PROFILE) +
            identityColumn(ctx, values, l.leftX, leftW) +
            appearanceColumn(ctx, values, l.leftX + leftW + l.columnGap, leftW) +
            settingsColumn(ctx, values, l.rightX, rightW) +
            commandsColumn(ctx, values, l.rightX + rightW + l.columnGap, rightW)
    }

    private fun columnHeader(x: Double, w: Double, text: String): List<PlaneElement> {
        val header = fitted("$title$text", w, s.subheading)
        val top = l.columnHeaderTop + (lineHeight(s.subheading) - lineHeight(header.scale)) / 2
        return column(x, top, w, header, center = true)
    }

    private fun fitted(line: String, w: Double, maxScale: Float) =
        Block(listOf(line), layout.scaleToFit(w, MinecraftFont.widthWithTags(line), maxScale))

    private fun identityColumn(ctx: PageContext, values: Map<String, String>, x: Double, w: Double): List<PlaneElement> {
        val player = ctx.player
        val identity = content.profile.identity
        val emote = player.location.layer?.id?.let { content.layer(it).whistle }?.let(Emotes::find)
        val whistle = if (emote == null) column(x, l.profileTop, w, body("$muted${content.profile.noWhistle}"), center = true)
        else listOf(image(x, l.profileTop, w, emote, (l.whistleSize / layout.textHeight(emote.height, 1f)).toFloat()))
        val blocks = identity.blocks.map { block ->
            body(block.lines.map { fill(it, values, player) }).copy(centerAsGroup = block.align == ProfileBlock.Align.LEFT)
        }
        val stack = column(x, l.profileTop + l.whistleSize + l.slotGap, w, blocks, center = true)
        val floor = (stack.maxOfOrNull { it.bottom } ?: (l.profileTop + l.whistleSize)) + l.slotGap
        val buttons = bottomGrid(x, w, buttons(ctx, identity.buttons, values), floor = floor)
        return columnHeader(x, w, fill(identity.header, values, player)) + whistle + stack + buttons
    }

    private fun appearanceColumn(ctx: PageContext, values: Map<String, String>, x: Double, w: Double): List<PlaneElement> {
        val player = ctx.player
        val appearance = content.profile.appearance
        val slotW = l.slotSize / layout.aspect
        val figureX = x + slotW + l.slotGap / layout.aspect
        val figureW = x + w - figureX
        val buttons = bottomGrid(figureX, figureW, buttons(ctx, appearance.buttons, values))
        val figureBottom = contentBottom(buttons)
        val hint = content.profile.run { if (ctx.state.figureGrabbed) figureGrabbedHint else figureHint }
        val figureTop = l.profileTop + l.figureHeadroom
        val figure = MannequinElement(figureX, figureTop, figureW, figureBottom - figureTop, player, ctx.state.figureTurn, label = hint) {
            ctx.state.figureGrabbed = !ctx.state.figureGrabbed
            ctx.refresh()
        }
        return columnHeader(x, w, appearance.title) + equipmentSlots(player, x, slotW) + figure + buttons
    }

    private fun equipmentSlots(player: Player, x: Double, slotW: Double): List<PlaneElement> {
        val gear = player.equipment
        return listOf("helmet" to gear.helmet, "chestplate" to gear.chestplate, "leggings" to gear.leggings, "boots" to gear.boots)
            .mapIndexedNotNull { i, (slot, item) ->
                item.takeUnless { it.isEmpty }?.let { ItemSlotElement(x, l.profileTop + i * (l.slotSize + l.slotGap), slotW, l.slotSize, it, slot, l.itemFill) }
            }
    }

    private fun settingsColumn(ctx: PageContext, values: Map<String, String>, x: Double, w: Double): List<PlaneElement> {
        val player = ctx.player
        val settings = content.profile.settings
        val rows = settings.rows.filter { it.visibleTo(player) }
        val toggles = rows.flatMapIndexed { i, row ->
            val actions = row.clickActions
            val onClick = if (actions.isEmpty()) null else fun() {
                actions.forEach { it.run(ctx) }
                // Toggle refreshes on its own
                if (actions.any { it !is GuideAction.Toggle }) ctx.refresh()
            }
            val label = fill(row.label, values, player).let { if (onClick == null) "$muted$it" else it }
            toggleRow(i, x, w, label, stateGlyph(row.state(player)), onClick)
        }
        val floor = l.profileTop + rows.size * l.settingRowH + l.slotGap
        val links = bottomGrid(x, w, buttons(ctx, settings.links, values), l.linkColumns, floor)
        return columnHeader(x, w, settings.title) + toggles + links
    }

    /** The glyph's hit box covers the whole row and its stable id lets a state flip reuse the display */
    private fun toggleRow(i: Int, x: Double, w: Double, label: String, glyph: String, onClick: (() -> Unit)?): List<PlaneElement> {
        val y = l.profileTop + i * l.settingRowH
        val glyphW = layout.textWidth(MinecraftFont.LINE_HEIGHT, s.compact)
        val textH = lineHeight(s.compact)
        val top = y + (l.settingRowH - textH) / 2
        val labelW = w - glyphW
        val text = column(x, top, labelW, fitted(label, labelW, s.compact))
        return text + OverlayElement(
            x + labelW, top, glyphW, textH, "$ink$glyph".miniMsg(), s.compact,
            label = label.withoutTags(),
            hit = Box(x, y, w, l.settingRowH),
            id = "toggle:$i",
            onClick = onClick,
        )
    }

    private fun commandsColumn(ctx: PageContext, values: Map<String, String>, x: Double, w: Double): List<PlaneElement> {
        val commands = content.profile.commands
        val header = columnHeader(x, w, commands.title)
        val categories = commands.categories
        val shown = categories.firstOrNull { it.id == ctx.state.commandCategory } ?: categories.firstOrNull() ?: return header
        val cells = categories.map { category ->
            if (category == shown) Block(listOf("$title<u>${category.button}"), s.compact, category.title)
            else link(category.button, category.title) { ctx.navigate { commandCategory = category.id } }
        }
        val tabs = if (categories.size < 2) emptyList() else bottomGrid(x, w, cells)
        val boxBottom = contentBottom(tabs)
        val lines = listOf("$title<b>${shown.title}") + shown.lines.map { fill(it, values, ctx.player) }
        val box = column(x, l.profileTop, w, lines.map { Block(listOf(it), s.compact) }, gap = l.compactGap).filter { it.bottom <= boxBottom }
        return header + box + tabs
    }

    private fun bottomGrid(x: Double, w: Double, cells: List<Block>, columns: Int = cells.size, floor: Double = 0.0): List<PlaneElement> {
        val height = grid(x, 0.0, w, columns, cells).maxOfOrNull { it.bottom } ?: return emptyList()
        return grid(x, maxOf(l.profileBottom - height, floor), w, columns, cells)
    }

    private fun contentBottom(buttons: List<PlaneElement>) = buttons.minOfOrNull { it.y - l.slotGap } ?: l.profileBottom

    private fun profileValues(ctx: PageContext): Map<String, String> {
        val player = ctx.player
        val data = player.playerDataOrNull
        val p = content.profile
        val whistle = player.location.layer?.id?.let { id -> content.layer(id).whistle }
        val guild = ctx.guild
        val guildName = guild?.let { MiniMessage.miniMessage().escapeTags(it.name) } ?: "$muted${p.noGuild}"
        return mapOf(
            "name" to player.name,
            "rank" to staffRank(player),
            "rank_icons" to rankIcons(player),
            "patreon" to if (player.patreonTier > 0) p.patreon else "",
            "whistle" to (whistle?.let { ":$it:" } ?: "$muted${p.noWhistle}"),
            "coins" to "${data?.orthCoinsHeld ?: 0}",
            "tokens" to "${data?.mittyTokensHeld ?: 0}",
            "deaths" to "${player.getStatistic(Statistic.DEATHS)}",
            "hours" to "${player.getStatistic(Statistic.PLAY_ONE_MINUTE).toLong().ticks.inWholeHours}",
            "guild" to guildLine(guild, guildName),
            "guild_name" to guildName,
            "pvp" to stateGlyph(Setting.PVP.isOn(player)),
            "keepinv" to stateGlyph(Setting.KEEP_INV.isOn(player)),
        )
    }

    private fun stateGlyph(state: Boolean?) = when (state) {
        true -> "<${c.marked}>${t.checked}"
        false -> "<${c.danger}>${t.unchecked}"
        null -> "<${c.dimmed}>${t.unknown}"
    }

    private fun staffRank(player: Player) = player.cachedLuckpermGroups.filter { it in sortedRanks }.minByOrNull { sortedRanks.getValue(it) }
        ?.let { ":player_profile_rank_$it:" }
        ?: "$muted${content.profile.noRank}"

    private fun rankIcons(player: Player) = displayRanks(player.cachedLuckpermGroups)
        .joinToString(" ") { ":player_profile_rank_$it:" }
        .ifEmpty { "$muted${content.profile.noRank}" }

    private fun guildLine(guild: GuildInfo?, name: String): String {
        if (guild == null) return name
        val info = content.profile.guildInfo.replace("{level}", "${guild.level}").replace("{members}", "${guild.members}")
        return "$name $muted$info"
    }
}
