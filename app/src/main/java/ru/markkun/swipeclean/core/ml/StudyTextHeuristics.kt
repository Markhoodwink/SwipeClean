package ru.markkun.swipeclean.core.ml

import java.util.Locale

object StudyTextHeuristics {

    private val studyKeywords = listOf(
        "paper",
        "document",
        "text",
        "handwriting",
        "screenshot",
        "whiteboard",
        "blackboard",
        "notebook",
        "book",
        "page",
        "receipt",
        "poster",
        "monitor",
        "computer monitor",
        "screen",
        "webpage",
    )

    private val keywordPatterns: List<Regex> = studyKeywords.map { keyword ->
        Regex("""\b${Regex.escape(keyword)}s?\b""")
    }

    fun isStudyOrDocument(
        hasFace: Boolean,
        textBlockCount: Int,
        textCharCount: Int,
        labels: List<MlImageLabel>,
    ): Boolean {
        if (hasFace) return false

        if (textBlockCount >= 3 ||
            textCharCount >= 35 ||
            (textBlockCount >= 2 && textCharCount >= 20)
        ) {
            return true
        }

        return labels.any { label ->
            matchesStudyKeyword(label.text) && (
                label.confidence >= 0.70f ||
                    (label.confidence >= 0.65f && textBlockCount >= 1)
                )
        }
    }

    fun countNonWhitespaceChars(text: String): Int = text.count { !it.isWhitespace() }

    private fun matchesStudyKeyword(rawLabel: String): Boolean {
        val normalized = rawLabel.trim().lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return false
        return keywordPatterns.any { pattern -> pattern.containsMatchIn(normalized) }
    }
}
