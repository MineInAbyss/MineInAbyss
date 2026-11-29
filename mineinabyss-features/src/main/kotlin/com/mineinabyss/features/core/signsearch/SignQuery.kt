package com.mineinabyss.features.core.signsearch

import java.text.Normalizer

/**
 * Comma separated terms, `word` matches anywhere, also inside longer words, and `"word"` only matches a whole word.
 * Terms are compared with formatting, spaces and symbols stripped and leetspeak folded,
 * so `b4d n.a.m.e` or a word split across lines still matches
 */
class SignQuery(raw: String) {
    private class Term(val label: String, val folded: String, val wholeWord: Boolean)

    private val parsed = raw.split(',').map { it.trim() }.mapNotNull(::parseTerm).distinctBy { it.label }
    val terms = parsed.map { it.label }

    fun matches(lines: List<String>): List<String> {
        val folded = fold(lines)
        return parsed.filter { occurrences(it, folded).any() }.map { it.label }
    }

    /** Per line, which characters belong to a match, spanning any symbols or line breaks inside it */
    fun highlights(lines: List<String>): List<BooleanArray> {
        val folded = fold(lines)
        val marks = lines.map { BooleanArray(it.length) }
        for (term in parsed) occurrences(term, folded).forEach { at ->
            val (start, end) = folded.origin(at) to folded.origin(at + term.folded.length - 1)
            for (line in start.line..end.line) {
                val (from, to) = (if (line == start.line) start.col else 0) to (if (line == end.line) end.col else lines[line].lastIndex)
                marks[line].fill(true, from, to + 1)
            }
        }
        return marks
    }

    private fun occurrences(term: Term, folded: Folded) =
        generateSequence(folded.text.indexOf(term.folded).takeIf { it >= 0 }) { folded.text.indexOf(term.folded, it + 1).takeIf { at -> at >= 0 } }
            .filter { !term.wholeWord || folded.isWholeWord(it, it + term.folded.length - 1) }

    private data class Position(val line: Int, val col: Int)

    /**
     * [text] holds the kept characters, [origins] packs the line and column each one came from,
     * and [wordStarts] marks kept characters that follow a separator or line break
     */
    private class Folded(val text: String, private val origins: LongArray, private val wordStarts: BooleanArray) {
        fun origin(index: Int) = Position((origins[index] ushr 32).toInt(), origins[index].toInt())
        fun isWholeWord(first: Int, last: Int) = wordStarts[first] && (last == text.lastIndex || wordStarts[last + 1])
    }

    private companion object {
        fun parseTerm(term: String): Term? {
            val quoted = term.length > 2 && term.startsWith('"') && term.endsWith('"')
            val folded = fold(listOf(if (quoted) term.removeSurrounding("\"") else term)).text
            return Term(term, folded, wholeWord = quoted).takeIf { folded.isNotEmpty() }
        }

        fun fold(lines: List<String>): Folded {
            val text = StringBuilder()
            val (origins, wordStarts) = ArrayList<Long>() to ArrayList<Boolean>()
            lines.forEachIndexed { line, string ->
                // Section sign formatting codes are two characters, § and the code
                var (formattingCode, separated) = false to true
                string.forEachIndexed { col, char ->
                    when {
                        formattingCode -> formattingCode = false
                        char == '§' -> formattingCode = true
                        else -> when (val folded = foldChar(char)) {
                            null -> separated = true
                            else -> {
                                text.append(folded)
                                origins += (line.toLong() shl 32) or col.toLong()
                                wordStarts += separated
                                separated = false
                            }
                        }
                    }
                }
            }
            return Folded(text.toString(), origins.toLongArray(), wordStarts.toBooleanArray())
        }

        /** The letter [char] stands in for, or null if it separates words */
        fun foldChar(char: Char): Char? {
            // NFKD splits off accents and maps lookalikes such as fullwidth letters to plain ones
            val base = if (char.code < 128) char else Normalizer.normalize(char.toString(), Normalizer.Form.NFKD)[0]
            return when (val lower = base.lowercaseChar()) {
                '4', '@' -> 'a'
                '8' -> 'b'
                '3' -> 'e'
                '6', '9' -> 'g'
                '1', '!', '|', 'l' -> 'i'
                '0' -> 'o'
                '5', '$' -> 's'
                '7' -> 't'
                else -> lower.takeIf { it.isLetterOrDigit() }
            }
        }
    }
}
