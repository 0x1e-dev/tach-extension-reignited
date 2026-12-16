package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.dto.SeriesDto
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class KavitaSmokeTest {
    private val fx = Fixture()

    @After
    fun tearDown() = fx.close()

    @Test
    fun `popular lists the series of the server and logs in first`() {
        val series = SeriesDto(id = 7, name = "Berserk", pages = 10, pagesRead = 0, userRating = 0f, format = 1, libraryId = 1, libraryName = "Manga")
        fx.route("POST", "/api/series/all-v2") {
            jsonResponse(testJson.encodeToString(listOf(series)))
                .addHeader("Pagination", """{"currentPage":1,"itemsPerPage":20,"totalItems":1,"totalPages":1}""")
        }
        val source = fx.source()

        val page = runBlocking { source.getPopularManga(1) }

        assertEquals(listOf("Berserk"), page.mangas.map { it.title })
        assertEquals("Bearer jwt-1", fx.requestsTo("/api/series/all-v2").single().getHeader("Authorization"))
    }
}
