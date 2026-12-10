package ru.markkun.swipeclean.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.markkun.swipeclean.core.database.MediaCategory

class MediaCategoryClassifierTest {

    @Test
    fun `classifies screenshot buckets in English and Russian`() {
        assertEquals(MediaCategory.SCREENSHOT, MediaCategoryClassifier.classify("Screenshots"))
        assertEquals(MediaCategory.SCREENSHOT, MediaCategoryClassifier.classify("  Скриншоты  "))
        assertEquals(MediaCategory.SCREENSHOT, MediaCategoryClassifier.classify("Screen Capture"))
        assertEquals(MediaCategory.SCREENSHOT, MediaCategoryClassifier.classify("ScreenCapture"))
        assertEquals(MediaCategory.SCREENSHOT, MediaCategoryClassifier.classify("Снимки экрана"))
    }

    @Test
    fun `classifies messenger buckets`() {
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("Telegram"))
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("Telegram Images"))
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("WhatsApp Images"))
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("Viber Images"))
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("VK"))
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("Messenger"))
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("Discord"))
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("Signal"))
        assertEquals(MediaCategory.MESSENGER, MediaCategoryClassifier.classify("Messages"))
    }

    @Test
    fun `screenshot rule takes priority over messenger and camera`() {
        assertEquals(MediaCategory.SCREENSHOT, MediaCategoryClassifier.classify("Telegram Screenshots"))
        assertFalse(MediaCategoryClassifier.isCameraBucket("Camera Screenshots"))
    }

    @Test
    fun `classifies unrelated buckets as OTHER`() {
        assertEquals(MediaCategory.OTHER, MediaCategoryClassifier.classify("Camera"))
        assertEquals(MediaCategory.OTHER, MediaCategoryClassifier.classify("Downloads"))
        assertEquals(MediaCategory.OTHER, MediaCategoryClassifier.classify("Wallpapers"))
        assertEquals(MediaCategory.OTHER, MediaCategoryClassifier.classify(""))
    }

    @Test
    fun `identifies camera buckets accurately`() {
        assertTrue(MediaCategoryClassifier.isCameraBucket("Camera"))
        assertTrue(MediaCategoryClassifier.isCameraBucket("DCIM"))
        assertTrue(MediaCategoryClassifier.isCameraBucket("  Камера "))
        assertTrue(MediaCategoryClassifier.isCameraBucket("Open Camera"))
        assertTrue(MediaCategoryClassifier.isCameraBucket("OpenCamera"))
        assertTrue(MediaCategoryClassifier.isCameraBucket("GCam"))
        assertTrue(MediaCategoryClassifier.isCameraBucket("100ANDRO"))
        assertTrue(MediaCategoryClassifier.isCameraBucket("100MEDIA"))

        assertFalse(MediaCategoryClassifier.isCameraBucket("Screenshots"))
        assertFalse(MediaCategoryClassifier.isCameraBucket("Telegram"))
        assertFalse(MediaCategoryClassifier.isCameraBucket("Downloads"))
        assertFalse(MediaCategoryClassifier.isCameraBucket(""))
    }
}
