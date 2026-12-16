package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KavitaRelatedTest {
    private val fx = Fixture()

    @After
    fun tearDown() = fx.close()

    private fun related(
        url: String,
        source: Kavita = fx.source(),
    ): Pair<List<SManga>, List<Throwable>> {
        val errors = mutableListOf<Throwable>()
        var result: List<SManga> = emptyList()
        runBlocking {
            source.getRelatedMangaList(SManga.create().apply { this.url = url }, { errors += it }) { (title, list), done ->
                assertEquals("Related", title)
                assertTrue(done)
                result = list
            }
        }
        return result to errors
    }

    private fun relItem(
        id: Int,
        name: String,
        library: String? = "Manga",
        libraryId: Int = 1,
        format: Int = 1,
        cover: String? = null,
    ) = """{"id":$id,"name":"$name","libraryId":$libraryId,"format":$format${if (library != null) ""","libraryName":"$library"""" else ""}${if (cover != null) ""","coverImage":"$cover"""" else ""}}"""

    private fun relatedJson(
        sequels: String = "",
        prequels: String = "",
        others: String = "",
        all: Boolean = false,
    ): String {
        val extra =
            if (all) {
                listOf("spinOffs", "adaptations", "sideStories", "characters", "contains", "alternativeSettings", "alternativeVersions", "doujinshis", "parent", "editions", "annuals")
                    .mapIndexed { i, k -> ""","$k":[${relItem(100 + i, "$k item")}]""" }
                    .joinToString("")
            } else {
                ""
            }
        return """{"sourceSeriesId":7,"sequels":[$sequels],"prequels":[$prequels],"others":[$others]$extra}"""
    }

    @Test
    fun `every relation becomes a prefixed title`() {
        fx.json("GET", "/api/Series/all-related", relatedJson(sequels = relItem(8, "Next", cover = "https://img/x.png"), prequels = relItem(9, "Before"), others = relItem(10, "Misc"), all = true))

        val (list, errors) = related("${fx.base}/api/Series/7")

        assertTrue(errors.isEmpty())
        assertEquals(14, list.size)
        assertEquals("[Sequel] Next", list[0].title)
        assertEquals("https://img/x.png", list[0].thumbnail_url)
        assertEquals("[Prequel] Before", list[1].title)
        assertEquals("${fx.base}/api/image/series-cover?seriesId=9&apiKey=${fx.apiKey}", list[1].thumbnail_url)
        assertEquals("[Other] Misc", list[7].title)
        assertTrue(list.all { it.initialized })
    }

    @Test
    fun `epubs are left out unless shown`() {
        fx.json("GET", "/api/Series/all-related", relatedJson(sequels = relItem(8, "Book", format = 3) + "," + relItem(9, "Manga")))

        assertEquals(listOf("[Sequel] Manga"), related("${fx.base}/api/Series/7").first.map { it.title })

        fx.prefs().edit().putBoolean("showEpub", true).commit()
        assertEquals(2, related("${fx.base}/api/Series/7").first.size)
    }

    @Test
    fun `the library of the current series is always allowed, others follow the feed setting`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(7, "Current", library = "Manga")) }
        fx.json("GET", "/api/Series/all-related", relatedJson(sequels = relItem(8, "Same", library = "Manga") + "," + relItem(9, "Other", library = "Comics", libraryId = 2)))
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Nowhere")).commit()
        val source = fx.source()
        runBlocking { source.getPopularManga(1) }
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Comics")).commit()

        val (list, _) = related("${fx.base}/api/Series/7", source)

        assertEquals(listOf("[Sequel] Same", "[Sequel] Other"), list.map { it.title })

        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Nowhere")).commit()
        assertEquals(listOf("[Sequel] Same"), related("${fx.base}/api/Series/7", source).first.map { it.title })
    }

    @Test
    fun `search libraries restrict suggestions when the feed is unrestricted`() {
        fx.json("GET", "/api/Series/all-related", relatedJson(sequels = relItem(8, "In", library = "Comics", libraryId = 2) + "," + relItem(9, "Out", library = "Books", libraryId = 3)))
        fx.prefs().edit().putStringSet("allowedLibrariesSearch", setOf("Comics")).commit()

        assertEquals(listOf("[Sequel] In"), related("${fx.base}/api/Series/7").first.map { it.title })
    }

    @Test
    fun `a library known only by id is resolved from the metadata`() {
        fx.metadata(libraries = """[{"id":2,"name":"Comics","type":1}]""")
        fx.json("GET", "/api/Series/all-related", relatedJson(sequels = relItem(8, "ById", library = null, libraryId = 2) + "," + relItem(9, "Lost", library = null, libraryId = 77)))
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Comics")).commit()
        val source = fx.source()
        fx.awaitMetadata()

        assertEquals(listOf("[Sequel] ById"), related("${fx.base}/api/Series/7", source).first.map { it.title })
    }

    @Test
    fun `a suggestion without any library is blocked`() {
        fx.json("GET", "/api/Series/all-related", relatedJson(sequels = relItem(9, "Lost", library = null, libraryId = 77)))

        assertTrue(related("${fx.base}/api/Series/7").first.isEmpty())
    }

    @Test
    fun `html or broken answers give an empty list`() {
        fx.json("GET", "/api/Series/all-related", "<html></html>")
        assertTrue(related("${fx.base}/api/Series/7").first.isEmpty())
        fx.json("GET", "/api/Series/all-related", "")
        assertTrue(related("${fx.base}/api/Series/7").first.isEmpty())
        fx.json("GET", "/api/Series/all-related", "{broken")
        assertTrue(related("${fx.base}/api/Series/7").first.isEmpty())
    }

    @Test
    fun `an invalid series id is reported to the handler`() {
        val (list, errors) = related("${fx.base}/api/Series/abc")

        assertTrue(list.isEmpty())
        assertEquals("Invalid series ID", errors.single().message)
    }

    @Test
    fun `reading list related titles are the series of its items`() {
        fx.json(
            "GET",
            "/api/ReadingList/items",
            """[{"id":1,"order":0,"chapterId":5,"seriesId":8,"seriesName":"A","libraryName":"M","readingListId":3},{"id":2,"order":1,"chapterId":6,"seriesId":8,"seriesName":"A","libraryName":"M","readingListId":3},{"id":3,"order":2,"chapterId":7,"seriesId":9,"seriesName":"B","libraryName":"M","readingListId":3},{"id":4,"order":3,"chapterId":8,"seriesId":10,"seriesName":"C","libraryName":"M","readingListId":3}]""",
        )
        fx.route("GET", "/api/Series/8") { jsonResponse(testJson.encodeToString(series(8, "Eight"))) }
        fx.route("GET", "/api/Series/9") { jsonResponse(testJson.encodeToString(series(9, "Nine", library = "Comics", libraryId = 2))) }
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Manga")).commit()

        val (list, errors) = related("${fx.base}/api/ReadingList/items?readingListId=3&source=readinglist")

        assertTrue(errors.isEmpty())
        assertEquals(listOf("Eight"), list.map { it.title })
    }

    @Test
    fun `an error answer gives an empty list`() {
        fx.json("GET", "/api/Series/all-related", "{}", code = 500)

        val (list, errors) = related("${fx.base}/api/Series/7")

        assertTrue(list.isEmpty())
        assertTrue(errors.isEmpty())
    }
}
