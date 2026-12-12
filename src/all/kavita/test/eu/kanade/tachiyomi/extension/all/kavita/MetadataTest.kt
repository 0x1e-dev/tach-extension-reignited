package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.source.model.SManga
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MetadataTest {
    @Test
    fun `maps age ratings and leaves unrated unknown`() {
        assertNull(contentRating(-1))
        assertNull(contentRating(0))
        assertNull(contentRating(1))
        assertEquals(SManga.ContentRating.Everyone, contentRating(3))
        assertEquals(SManga.ContentRating.Teen, contentRating(8))
        assertEquals(SManga.ContentRating.Mature, contentRating(10))
        assertEquals(SManga.ContentRating.Adults, contentRating(14))
    }

    @Test
    fun `keeps web links only`() {
        val links = externalLinks("https://www.anilist.co/manga/1, javascript:alert(1),,not a link")
        assertEquals(listOf("anilist.co"), links.map { it.label })
    }

    @Test
    fun `reads tracker ids`() {
        val links = "https://anilist.co/manga/30002/x,https://myanimelist.net/manga/2,https://www.mangaupdates.com/series/10/x"
        assertEquals(
            mapOf(
                SManga.Tracker.AniList to "30002",
                SManga.Tracker.MyAnimeList to "7",
                SManga.Tracker.MangaUpdates to "36",
            ),
            trackerIds(links, aniListId = 0, malId = 7, mangaBakaId = 0),
        )
    }

    @Test
    fun `drops repeated and matching titles`() {
        assertEquals(listOf("B"), altTitles("A", "a", "B", "B", "", null))
    }
}
