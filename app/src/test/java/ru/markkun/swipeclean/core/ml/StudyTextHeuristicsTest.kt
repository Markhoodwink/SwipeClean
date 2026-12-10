package ru.markkun.swipeclean.core.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyTextHeuristicsTest {

    @Test
    fun `countNonWhitespaceChars excludes spaces tabs and newlines`() {
        val sample = "  Hello\tworld\n\r  123  "
        assertEquals(13, StudyTextHeuristics.countNonWhitespaceChars(sample))
        assertEquals(0, StudyTextHeuristics.countNonWhitespaceChars("   \n\t  "))
    }

    @Test
    fun `printed or screen text detects when textBlockCount is at least 3`() {
        assertTrue(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 3,
                textCharCount = 12,
                labels = emptyList(),
            ),
        )
    }

    @Test
    fun `printed or screen text detects when textCharCount is at least 35`() {
        assertTrue(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 1,
                textCharCount = 35,
                labels = emptyList(),
            ),
        )
    }

    @Test
    fun `printed or screen text detects when textBlockCount is 2 and textCharCount is 20`() {
        assertTrue(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 2,
                textCharCount = 20,
                labels = emptyList(),
            ),
        )
    }

    @Test
    fun `text below thresholds without matching labels returns false`() {
        assertFalse(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 2,
                textCharCount = 19,
                labels = emptyList(),
            ),
        )
        assertFalse(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 1,
                textCharCount = 34,
                labels = emptyList(),
            ),
        )
    }

    @Test
    fun `handwritten Cyrillic notes detected via Handwriting label at 0_72 with 0 OCR chars`() {
        assertTrue(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 0,
                textCharCount = 0,
                labels = listOf(MlImageLabel(text = "Handwriting", confidence = 0.72f)),
            ),
        )
    }

    @Test
    fun `Paper label at 0_66 detects only when at least 1 text block exists`() {
        assertTrue(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 1,
                textCharCount = 5,
                labels = listOf(MlImageLabel(text = "Paper", confidence = 0.66f)),
            ),
        )

        assertFalse(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 0,
                textCharCount = 0,
                labels = listOf(MlImageLabel(text = "Paper", confidence = 0.66f)),
            ),
        )
    }

    @Test
    fun `screen monitor whiteboard receipt notebook and webpage labels trigger at 0_70`() {
        val matchingLabels = listOf(
            "Screen",
            "Monitor",
            "Computer monitor",
            "Whiteboard",
            "Blackboard",
            "Receipt",
            "Notebook",
            "Book",
            "Page",
            "Poster",
            "Screenshot",
            "Webpage",
            "Document",
            "Text",
            "  paper  ",
        )

        for (labelText in matchingLabels) {
            assertTrue(
                "Expected label '$labelText' to match",
                StudyTextHeuristics.isStudyOrDocument(
                    hasFace = false,
                    textBlockCount = 0,
                    textCharCount = 0,
                    labels = listOf(MlImageLabel(text = labelText, confidence = 0.70f)),
                ),
            )
        }
    }

    @Test
    fun `matching label below 0_65 never triggers even with 1 text block`() {
        assertFalse(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 1,
                textCharCount = 10,
                labels = listOf(MlImageLabel(text = "Document", confidence = 0.64f)),
            ),
        )
    }

    @Test
    fun `face protection always returns false despite strong document signals`() {
        assertFalse(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = true,
                textBlockCount = 10,
                textCharCount = 200,
                labels = listOf(MlImageLabel(text = "Document", confidence = 0.99f)),
            ),
        )
    }

    @Test
    fun `plain landscapes cats and unrelated labels return false`() {
        assertFalse(
            StudyTextHeuristics.isStudyOrDocument(
                hasFace = false,
                textBlockCount = 0,
                textCharCount = 0,
                labels = listOf(
                    MlImageLabel(text = "Landscape", confidence = 0.95f),
                    MlImageLabel(text = "Cat", confidence = 0.92f),
                    MlImageLabel(text = "Sky", confidence = 0.89f),
                    MlImageLabel(text = "Wallpaper", confidence = 0.85f),
                ),
            ),
        )
    }
}
