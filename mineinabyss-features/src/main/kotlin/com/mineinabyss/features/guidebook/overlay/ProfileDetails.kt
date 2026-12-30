package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.Article
import com.mineinabyss.features.guidebook.config.GuideAction
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.ProfileSetting
import com.mineinabyss.features.guidebook.config.StatSection
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.MinecraftFont
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.TextBlock
import com.mineinabyss.idofront.textcomponents.miniMsg

private val tags = Regex("<[^>]+>")
private val soleEmote = Regex(":([a-z0-9_]+):")

/** A cell that is only an emote, drawn at the emote's own height rather than a text line's */
private val TextBlock.icon get() = lines.singleOrNull()?.replace(tags, "")?.trim()
    ?.let { soleEmote.matchEntire(it) }?.groupValues?.get(1)?.let(Emotes::find)

private typealias Row = (y: Double) -> List<PlaneElement>

/** What the right page of the profile shows besides the backgrounds */
class ProfileDetails(
    style: GuideStyle,
    images: GuideImages,
    content: GuideContent,
    private val article: (Article) -> OverlayPage,
) : ProfileWidgets(style, images, content) {
    private class Section(val title: String, val rows: List<Row>)

    private val x = l.rightX
    private val w = l.rightW

    fun stats(ctx: OverlayBook.Screen, shown: ProfileData, values: Map<String, String>): List<PlaneElement> {
        val stats = content.profile.stats
        val showsDiscord = ctx.own || shown.profile.showDiscord
        fun fill(text: String) = fill(text, values, shown.player)
        fun section(section: StatSection): Section {
            val lines = section.lines.map { line(fitted(fill(it), w, s.small)) }
            val rows = section.rows.filter { showsDiscord || "{discord}" !in it.value }
            return Section(section.title, lines + rows.map { row -> { y -> stat(row.label, fill(row.value), y) } })
        }

        val guild = if (shown.guild == null) Section(stats.guild.title, listOf(line("$muted${content.profile.noGuild}"))) else section(stats.guild)
        return stacked(listOf(guild, section(stats.record), section(stats.advancements)))
    }

    fun settings(ctx: OverlayBook.Screen, values: Map<String, String>): List<PlaneElement> {
        val settings = content.profile.settings
        val sections = settings.sections.map { section ->
            Section(section.title, section.rows.filter { it.visibleTo(ctx.player) }.map { row -> { y -> toggle(ctx, row, values, y) } })
        }
        return stacked(sections) + inline(x, p.bottom.y, buttons(ctx, settings.links, values))
    }

    fun help(ctx: OverlayBook.Screen, values: Map<String, String>): List<PlaneElement> {
        val help = content.profile.help
        val articles = content.gameplay.articles.map { a -> line(link(a.title) { ctx.open(article(a)) }) }
        val sections = stacked(listOf(Section(help.title, articles), Section(content.profile.commands.title, commandRows(ctx, values))))
        val links = buttons(ctx, help.links, values)
        return sections.filter { it.bottom <= p.bottom.y } + evenRow(p.bottom.y, links)
    }

    private fun stacked(sections: List<Section>): List<PlaneElement> {
        var top = p.titleTop
        return sections.flatMapIndexed { i, section ->
            val heading = if (i == 0) listOf(rightTitle(section.title)) else column(x, top, w, TextBlock(listOf("$title${section.title}"), s.subheading))
            val rowTop = top + p.contentTop - p.titleTop
            top = rowTop + section.rows.size * p.rowHeight + p.sectionGap
            heading + section.rows.flatMapIndexed { row, build -> build(rowTop + row * p.rowHeight) }
        }
    }

    private fun line(text: String) = line(small(text))

    private fun line(block: TextBlock): Row = { y -> column(x, y, w, block) }

    private fun stat(label: String, value: String, y: Double): List<PlaneElement> {
        val left = small(label)
        val right = fitted("$title$value", w - left.width - l.columnGap, s.small)
        return column(x, y, left.width, left) + column(x + w - right.width, y, right.width, right)
    }

    /** The glyph's hit box covers the whole row and its stable id lets a state flip reuse the display */
    private fun toggle(ctx: OverlayBook.Screen, row: ProfileSetting, values: Map<String, String>, y: Double): List<PlaneElement> {
        val actions = row.clickActions
        val color = if (actions.isEmpty()) muted else ""
        val glyphW = layout.textWidth(MinecraftFont.LINE_HEIGHT, s.small)
        val labelW = w - glyphW
        val label = fitted("$color${fill(row.label, values, ctx.player)}", labelW, s.small)
        return column(x, y, labelW, label) + OverlayElement(
            x + labelW, y, glyphW, lineHeight(s.small), "$ink${stateGlyph(row.state(ctx.player))}".miniMsg(), s.small,
            hit = Box(x, y, w, p.rowHeight),
            id = "toggle:${row.label}",
            onClick = { click(ctx, actions) }.takeIf { actions.isNotEmpty() },
        )
    }

    private fun click(ctx: OverlayBook.Screen, actions: List<GuideAction>) {
        actions.forEach { it.run(ctx) }
        // Toggle refreshes on its own
        if (actions.any { it !is GuideAction.Toggle }) ctx.refresh()
    }

    private fun stateGlyph(state: Boolean?) = when (state) {
        true -> "<${c.marked}>${t.checked}"
        false -> "<${c.danger}>${t.unchecked}"
        null -> "<${c.dimmed}>${t.unknown}"
    }

    private fun commandRows(ctx: OverlayBook.Screen, values: Map<String, String>): List<Row> {
        val categories = content.profile.commands.categories
        val shown = categories.firstOrNull { it.id == ctx.state.commandCategory } ?: categories.firstOrNull() ?: return emptyList()
        val tabs = categories.map { category ->
            if (category == shown) small("$title<u>${category.button}")
            else link(category.button, category.title) { ctx.navigate { commandCategory = category.id } }.copy(scale = s.small)
        }
        val tabRow: Row = { y -> inline(x, y, tabs) }
        return listOf(tabRow) + shown.lines.map { line(fill(it, values, ctx.player)) }
    }

    /** Every cell shares the scale that fits the widest word, since wrap cuts a word too wide for its cell mid-word */
    private fun evenRow(top: Double, cells: List<TextBlock>): List<PlaneElement> {
        if (cells.isEmpty()) return emptyList()

        val gapW = l.slotGap / layout.aspect
        val cellW = (w - gapW * (cells.size - 1)) / cells.size
        val widestWord = cells.flatMap { it.lines }.flatMap { it.split(' ') }.maxOf(MinecraftFont::widthWithTags)
        val scale = layout.scaleToFit(cellW, widestWord, s.compact)
        fun build(i: Int, y: Double) = cell(cells[i], x + i * (cellW + gapW), y, cellW, scale)

        val heights = cells.indices.map { i -> build(i, top).maxOf { it.bottom } - top }
        val rowH = heights.max()
        return cells.indices.flatMap { build(it, top + (rowH - heights[it]) / 2) }
    }

    private fun cell(block: TextBlock, left: Double, top: Double, cellW: Double, scale: Float): List<PlaneElement> {
        val emote = block.icon ?: return column(left, top, cellW, block.copy(scale = scale), center = true)
        return listOf(image(left, top, cellW, emote, layout.scaleToFit(cellW, Emotes.width(emote), s.button), block.label, block.onClick))
    }
}
