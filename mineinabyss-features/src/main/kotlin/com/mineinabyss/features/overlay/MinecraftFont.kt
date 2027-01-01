package com.mineinabyss.features.overlay

import io.papermc.paper.adventure.PaperAdventure
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.minecraft.network.chat.Style
import java.util.Optional

object MinecraftFont {
    const val LINE_HEIGHT = 10
    const val ASCENT = 7

    /** Keeps the client from wrapping a line again after [wrap] did */
    const val WRAP_SLACK = 8
    const val SPACE_WIDTH = 4
    private const val DEFAULT_WIDTH = 6

    /** What the game puts in the text of a component for a head or sprite */
    private const val OBJECT = '\uFFFC'

    /** Head and sprite components render as an 8 px glyph plus the 1 px gap */
    private const val OBJECT_WIDTH = 9

    /** Vanilla advance widths including the 1 px gap */
    private val widths = mapOf(
        ' ' to SPACE_WIDTH, '!' to 2, '"' to 4, '\'' to 2, '(' to 4, ')' to 4, '*' to 4, ',' to 2, '.' to 2, ':' to 2, ';' to 2,
        '<' to 5, '>' to 5, '@' to 7, 'I' to 4, '[' to 4, ']' to 4, '`' to 3, 'f' to 5, 'i' to 2, 'k' to 5, 'l' to 3, 't' to 4,
        '{' to 4, '|' to 2, '}' to 4, '~' to 7, '★' to 8, '✔' to 8, '☐' to 10, '☑' to 10, OBJECT to OBJECT_WIDTH,
    )

    private val tag = Regex("""(?<!\\)<[^>]+>""")
    private val emoteTag = Regex(":[a-z0-9_]+:")
    private val formatting = setOf("b", "i", "u", "st", "obf", "bold", "italic", "underlined")
    private val boldTags = setOf("b", "bold")
    private val objectTags = setOf("head", "sprite")

    private fun emote(match: MatchResult) = Emotes.find(match.value.trim(':'))

    private fun emotes(text: String) = emoteTag.findAll(text).mapNotNull(::emote).toList()

    private fun plain(text: String) = emoteTag.replace(text.replace("\\<", "<")) { if (emote(it) != null) "" else it.value }

    private fun glyphs(text: String) = plain(text).let { it.codePointCount(0, it.length) } + emotes(text).size

    private fun closes(body: String) = body.startsWith("/") || body.startsWith("!") || body.endsWith(":false")

    private fun tagName(body: String) = body.trimStart('/', '!').substringBefore(':')

    private fun isColor(name: String) = NamedTextColor.NAMES.value(name) != null || TextColor.fromHexString(name) != null

    private fun objectsWidth(text: String) = tag.findAll(text).count { tagName(it.value.trim('<', '>')) in objectTags } * OBJECT_WIDTH

    fun width(text: String): Int {
        // Bitmap glyphs get the same 1 px gap as the vanilla font
        return plain(text).codePoints().map { widths[it.toChar()] ?: DEFAULT_WIDTH }.sum() + emotes(text).sumOf { Emotes.width(it) + 1 }
    }

    fun widthWithTags(line: String): Int {
        var total = 0
        var start = 0
        var bold = false
        for (match in tag.findAll(line)) {
            total += chunkWidth(line.substring(start, match.range.first), bold) + objectsWidth(match.value)
            val body = match.value.trim('<', '>')
            if (tagName(body) in boldTags) bold = !closes(body)
            start = match.range.last + 1
        }
        return total + chunkWidth(line.substring(start), bold)
    }

    /** Translations are measured in the server's language */
    fun width(line: Component): Int {
        var width = 0
        PaperAdventure.asVanilla(line).visit({ style, text ->
            width += chunkWidth(text, style.isBold)
            Optional.empty<Unit>()
        }, Style.EMPTY)
        return width
    }

    private fun chunkWidth(chunk: String, bold: Boolean) = width(chunk) + if (bold) glyphs(chunk) else 0

    fun wrap(text: String, maxWidth: Int): List<String> {
        val lines = mutableListOf<String>()
        var line = StringBuilder()
        var lineWidth = 0
        val open = mutableListOf<String>()
        fun reopen() = open.joinToString("") { "<$it>" }
        fun close() = open.asReversed().joinToString("") { "</$it>" }
        for (rawWord in text.split(' ')) {
            val fits = width(tag.replace(rawWord, "")) <= maxWidth || tag.containsMatchIn(rawWord)
            val pieces = if (fits) listOf(rawWord) else rawWord.chunked(maxOf(1, maxWidth / DEFAULT_WIDTH))
            for (word in pieces) {
                val bare = tag.replace(word, "")
                val w = chunkWidth(bare, bold = open.any { it in boldTags }) + objectsWidth(word)
                val spaced = if (line.isEmpty()) w else lineWidth + SPACE_WIDTH + w
                if (line.isNotEmpty() && spaced > maxWidth) {
                    lines += line.append(close()).toString()
                    line = StringBuilder(reopen()).append(word)
                    lineWidth = w
                } else {
                    if (line.isNotEmpty()) line.append(' ')
                    line.append(word)
                    lineWidth = spaced
                }
                tag.findAll(word).forEach { m ->
                    val body = m.value.trim('<', '>')
                    val name = tagName(body)
                    when {
                        name == "reset" -> open.clear()
                        closes(body) -> open.lastIndexOf(name).takeIf { it >= 0 }?.let { open.subList(it, open.size).clear() }
                        name in formatting || (body == name && isColor(name)) -> open += name
                    }
                }
            }
        }
        lines += line.toString()
        return lines
    }
}
