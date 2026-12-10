package ru.markkun.swipeclean.core.search

import java.util.Locale

/**
 * Sanitizes user search queries into safe SQLite FTS4 MATCH expressions,
 * normalizes OCR text for indexing, and extracts contextual result snippets.
 */
object FtsQuerySanitizer {

    const val MAX_INDEXED_TEXT_CHARS = 4000
    const val MAX_QUERY_TOKENS = 8

    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Converts [rawQuery] into a safe FTS4 prefix query such as `"мгту* 2026*"`,
     * or returns `null` if no alphanumeric tokens remain.
     */
    fun buildFtsMatchQuery(rawQuery: String): String? {
        val tokens = tokenizeQuery(rawQuery)
        if (tokens.isEmpty()) return null
        return tokens.joinToString(separator = " ") { token -> "$token*" }
    }

    /**
     * Collapses whitespace runs in [rawText], trims, and caps length at [MAX_INDEXED_TEXT_CHARS].
     */
    fun normalizeTextForIndex(rawText: String): String {
        return rawText
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .take(MAX_INDEXED_TEXT_CHARS)
    }

    /**
     * Extracts a readable snippet around the earliest matching query token in [fullText].
     */
    fun extractSnippet(
        fullText: String,
        query: String,
        maxLength: Int = 110,
    ): String {
        val normalized = fullText.replace(WHITESPACE_REGEX, " ").trim()
        if (normalized.isEmpty()) return ""
        val safeMaxLength = maxLength.coerceAtLeast(1)
        if (normalized.length <= safeMaxLength) return normalized

        val tokens = tokenizeQuery(query)
        val matchIndex = tokens
            .mapNotNull { token ->
                val idx = normalized.indexOf(token, ignoreCase = true)
                if (idx >= 0) idx else null
            }
            .minOrNull()

        if (matchIndex == null || matchIndex < safeMaxLength / 3) {
            return normalized.take(safeMaxLength).trimEnd() + "…"
        }

        val start = (matchIndex - safeMaxLength / 3).coerceAtLeast(0)
        val end = (start + safeMaxLength).coerceAtMost(normalized.length)
        val window = normalized.substring(start, end).trim()
        return buildString {
            if (start > 0) append('…')
            append(window)
            if (end < normalized.length) append('…')
        }
    }

    private fun tokenizeQuery(rawQuery: String): List<String> {
        if (rawQuery.isBlank()) return emptyList()
        val lowered = rawQuery.lowercase(Locale.ROOT)
        val cleaned = buildString(lowered.length) {
            for (ch in lowered) {
                append(if (ch.isLetterOrDigit()) ch else ' ')
            }
        }
        return cleaned
            .split(WHITESPACE_REGEX)
            .asSequence()
            .filter { it.isNotEmpty() }
            .take(MAX_QUERY_TOKENS)
            .toList()
    }
}
