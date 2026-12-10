package ru.markkun.swipeclean.core.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FtsQuerySanitizerTest {

    @Test
    fun `buildFtsMatchQuery handles Cyrillic and Latin prefix queries`() {
        assertEquals("мгту* 2026*", FtsQuerySanitizer.buildFtsMatchQuery("МГТУ 2026"))
        assertEquals("linear* algebra* 101*", FtsQuerySanitizer.buildFtsMatchQuery("Linear Algebra 101"))
    }

    @Test
    fun `buildFtsMatchQuery strips FTS4 operators and punctuation`() {
        assertEquals(
            "foo* or* bar* baz* qux*",
            FtsQuerySanitizer.buildFtsMatchQuery("\"foo* OR bar:baz -qux\""),
        )
        assertEquals(
            "физика* 2* семестр*",
            FtsQuerySanitizer.buildFtsMatchQuery("(физика: 2-семестр!)"),
        )
    }

    @Test
    fun `buildFtsMatchQuery caps tokens at MAX_QUERY_TOKENS`() {
        val query = "one two three four five six seven eight nine ten"
        assertEquals(
            "one* two* three* four* five* six* seven* eight*",
            FtsQuerySanitizer.buildFtsMatchQuery(query),
        )
    }

    @Test
    fun `buildFtsMatchQuery returns null for blank or punctuation-only input`() {
        assertNull(FtsQuerySanitizer.buildFtsMatchQuery(""))
        assertNull(FtsQuerySanitizer.buildFtsMatchQuery("   \t\n  "))
        assertNull(FtsQuerySanitizer.buildFtsMatchQuery("*** \"\" :: -- () !@#"))
    }

    @Test
    fun `normalizeTextForIndex collapses whitespace and caps at MAX_INDEXED_TEXT_CHARS`() {
        val raw = "  Лекция   1.\n\n\tМатематический   анализ  "
        assertEquals("Лекция 1. Математический анализ", FtsQuerySanitizer.normalizeTextForIndex(raw))

        val oversized = "a".repeat(FtsQuerySanitizer.MAX_INDEXED_TEXT_CHARS + 500)
        val normalized = FtsQuerySanitizer.normalizeTextForIndex(oversized)
        assertEquals(FtsQuerySanitizer.MAX_INDEXED_TEXT_CHARS, normalized.length)
    }

    @Test
    fun `extractSnippet centers window around matched word`() {
        val prefix = "Введение в предмет без ключевого слова и дополнительный длинный текст для смещения окна поиска "
        val target = "интеграл Лебега"
        val suffix = " и последующие теоремы о сходимости функциональных последовательностей в конце конспекта."
        val fullText = prefix + target + suffix

        val snippet = FtsQuerySanitizer.extractSnippet(
            fullText = fullText,
            query = "лебега",
            maxLength = 60,
        )

        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
        assertTrue(snippet.contains("Лебега"))
    }

    @Test
    fun `extractSnippet handles short text blank text and near-start matches`() {
        assertEquals("", FtsQuerySanitizer.extractSnippet("   \n  ", "тест"))
        assertEquals("Короткая заметка", FtsQuerySanitizer.extractSnippet("  Короткая   заметка ", "заметка"))

        val longText = "Начало конспекта по физике и много длинного продолжения после первых слов для проверки обрезки"
        val nearStart = FtsQuerySanitizer.extractSnippet(longText, "конспекта", maxLength = 45)
        assertFalse(nearStart.startsWith("…"))
        assertTrue(nearStart.endsWith("…"))
    }
}
