package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterType
import org.junit.Assert.assertEquals
import org.junit.Test

class ChapterNumberTest {
    @Test
    fun `orders chapters above volumes above specials`() {
        val chapter = chapterSortKey(ChapterType.Chapter, 1.0, -100000.0, 1)
        val chapterZero = chapterSortKey(ChapterType.Chapter, 0.0, -100000.0, 1)
        val volume30 = chapterSortKey(ChapterType.SingleFileVolume, -100000.0, 30.0, 1)
        val volume1 = chapterSortKey(ChapterType.SingleFileVolume, -100000.0, 1.0, 1)
        val special = chapterSortKey(ChapterType.Special, 100000.0, 100000.0, 1)

        val keys = listOf(chapter, volume30, volume1, chapterZero, special)
        assertEquals(keys.sortedDescending(), keys)
    }

    @Test
    fun `salts merged chapters`() {
        assertEquals("5.002", formatNumber(chapterSortKey(ChapterType.Regular, 5.0, 1.0, 2)))
    }

    @Test
    fun `formats numbers as the library takes them`() {
        assertEquals("0", formatNumber(0.0))
        assertEquals("10", formatNumber(10.0))
        assertEquals("10.5", formatNumber(10.5))
    }
}
