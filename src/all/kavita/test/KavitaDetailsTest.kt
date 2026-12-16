package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.dto.ReadingListDto
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class KavitaDetailsTest {
    private val fx = Fixture()

    @After
    fun tearDown() = fx.close()

    private fun detailsJson(
        status: Int? = 2,
        ratings: String = """[{"averageScore":4.5}]""",
        library: String = "Manga",
        genres: String = """[{"id":1,"title":"Action"},{"id":2,"title":"Seinen"},{"id":3,"title":"Full Color"}]""",
        tags: String = """[{"id":4,"title":"Drama"},{"id":5,"title":"Action"}]""",
    ) = """{"seriesId":7,"libraryName":"$library","libraryId":1,"summary":"A summary","genres":$genres,"tags":$tags,
        "writers":[{"id":1,"name":"Miura"},{"id":2,"name":"Other"}],"coverArtists":[{"id":3,"name":"Artist"}],
        "publicationStatus":${status ?: "null"},"ratings":$ratings}"""

    private fun manga(url: String = "${fx.base}/api/Series/7") = SManga.create().apply { this.url = url }

    private fun details(
        source: Kavita,
        m: SManga = manga(),
    ): SManga = runBlocking { source.getMangaDetails(m) }

    private fun cachedSource(): Kavita {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(7, "Berserk", library = "Manga")) }
        val source = fx.source()
        runBlocking { source.getPopularManga(1) }
        return source
    }

    @Test
    fun `details of a cached series fill every field`() {
        fx.json("GET", "/api/series/metadata", detailsJson())
        fx.json("GET", "/api/Metadata/series-detail-plus", """{"series":{"averageScore":3.26,"summary":"x"}}""")
        val source = cachedSource()

        val m = details(source)

        assertEquals("Berserk", m.title)
        assertEquals("${fx.base}/api/Series/7", m.url)
        assertEquals("Miura, Other", m.author)
        assertEquals("Artist", m.artist)
        assertEquals("⭐ Score: 3.3\n\nA summary", m.description)
        assertEquals(SManga.COMPLETED, m.status)
        assertEquals("Action, Drama, Full Color", m.genre)
        assertTrue(m.initialized)
        assertEquals("${fx.base}/api/image/series-cover?seriesId=7&apiKey=${fx.apiKey}", m.thumbnail_url)
    }

    @Test
    fun `grouped tags are used when the setting is on`() {
        fx.json("GET", "/api/series/metadata", detailsJson())
        fx.prefs().edit().putBoolean("GroupTags", true).commit()

        val m = details(cachedSource())

        assertEquals("Type:Manga, Demographic:Seinen, Formats:Full Color, Genres:Action, Tags:Drama", m.genre)
    }

    @Test
    fun `publication status is mapped`() {
        val expected = mapOf(0 to SManga.ONGOING, 1 to SManga.ON_HIATUS, 2 to SManga.COMPLETED, 3 to SManga.CANCELLED, 4 to SManga.PUBLISHING_FINISHED, 9 to SManga.UNKNOWN)
        val source = cachedSource()
        expected.forEach { (code, status) ->
            fx.json("GET", "/api/series/metadata", detailsJson(status = code))
            assertEquals("status $code", status, details(source).status)
        }
        fx.json("GET", "/api/series/metadata", detailsJson(status = null))
        assertEquals(SManga.UNKNOWN, details(source).status)
    }

    @Test
    fun `a series that is not cached is fetched`() {
        fx.json("GET", "/api/series/metadata", detailsJson(status = 0))
        fx.json("GET", "/api/Series/7", testJson.encodeToString(series(7, "Fetched", library = null)))
        val source = fx.source()

        val m = details(source)

        assertEquals("Fetched", m.title)
        assertEquals("${fx.base}/Series/7", m.url)
        assertEquals(SManga.ONGOING, m.status)
        assertEquals("Miura, Other", m.author)
        assertEquals("Action, Drama, Full Color", m.genre)
    }

    @Test
    fun `grouped tags on an uncached series use the library of the details`() {
        fx.json("GET", "/api/series/metadata", detailsJson())
        fx.json("GET", "/api/Series/7", testJson.encodeToString(series(7, "Fetched")))
        fx.prefs().edit().putBoolean("GroupTags", true).commit()

        val m = details(fx.source())

        assertTrue(m.genre!!.startsWith("Type:Manga"))
    }

    @Test
    fun `details without a summary are rejected`() {
        fx.json("GET", "/api/series/metadata", """{"seriesId":7}""")
        val source = fx.source()

        val e = runCatching { details(source) }.exceptionOrNull()

        assertTrue(e is IOException)
        assertTrue(e!!.message!!.contains(source.intl["check_version"]))
    }

    private fun ratingLine(plus: MockResponse?): String? {
        fx.json("GET", "/api/series/metadata", detailsJson())
        if (plus != null) fx.route("GET", "/api/Metadata/series-detail-plus") { plus }
        val m = details(cachedSource())
        return m.description!!.lines().firstOrNull()?.takeIf { it.startsWith("⭐") }
    }

    @Test
    fun `the rating comes from the plus endpoint, then the ratings list, then the metadata`() {
        assertEquals("⭐ Score: 3.3", ratingLine(jsonResponse("""{"series":{"averageScore":3.26}}""")))
        assertEquals("⭐ Score: 2.0", ratingLine(jsonResponse("""{"ratings":[{"averageScore":2.0}]}""")))
        assertEquals("⭐ Score: 4.5", ratingLine(jsonResponse("""{"series":{"averageScore":0}}""").also { }.let { jsonResponse("""{"ratings":[]}""") }))
        assertNull(ratingLine(jsonResponse("""{"series":{"averageScore":0},"ratings":[{"averageScore":0}]}""")))
    }

    @Test
    fun `a failing plus endpoint falls back to the rating in the metadata`() {
        assertEquals("⭐ Score: 4.5", ratingLine(jsonResponse("{}", code = 404)))
        assertEquals("⭐ Score: 4.5", ratingLine(jsonResponse("<html>nope</html>")))
        assertEquals("⭐ Score: 4.5", ratingLine(jsonResponse("   ")))
        assertEquals("⭐ Score: 4.5", ratingLine(jsonResponse("{broken")))
        assertEquals("⭐ Score: 4.5", ratingLine(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START)))
    }

    @Test
    fun `no score anywhere means no rating line`() {
        fx.json("GET", "/api/series/metadata", detailsJson(ratings = "[]"))
        fx.json("GET", "/api/Metadata/series-detail-plus", "{}", code = 404)

        assertEquals("A summary", details(cachedSource()).description)
    }

    @Test
    fun `no score from a broken plus answer and empty ratings`() {
        fx.json("GET", "/api/series/metadata", detailsJson(ratings = "[]"))
        fx.json("GET", "/api/Metadata/series-detail-plus", "<html>")
        assertEquals("A summary", details(cachedSource()).description)
        fx.json("GET", "/api/Metadata/series-detail-plus", "{broken")
        assertEquals("A summary", details(fx.sources.single()).description)
    }

    // --- thumbnails -------------------------------------------------------------------------

    private fun volumesJson(vararg v: eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto) = testJson.encodeToString(v.toList())

    private val sfv = chapterDto(number = "-100000", min = -100000.0)

    private fun coverSource(
        type: Int,
        vararg volumes: eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto,
    ): Kavita {
        fx.metadata(libraries = """[{"id":1,"name":"Manga","type":$type}]""")
        fx.json("GET", "/api/series/metadata", detailsJson())
        fx.json("GET", "/api/Series/volumes", volumesJson(*volumes))
        fx.json("GET", "/api/Series/7", testJson.encodeToString(series(7, "Berserk")))
        fx.prefs().edit().putBoolean("LastVolumeCover", true).commit()
        val source = cachedSource()
        fx.awaitMetadata()
        return source
    }

    private val static get() = "${fx.base}/api/image/series-cover?seriesId=7&apiKey=${fx.apiKey}"

    @Test
    fun `the cover is the first unread volume`() {
        val source =
            coverSource(
                0,
                volumeDto(id = 11, min = 1.0, pages = 10, pagesRead = 10, hasCover = true, chapters = listOf(sfv)),
                volumeDto(id = 12, min = 2.0, pages = 10, pagesRead = 0, hasCover = true, chapters = listOf(sfv)),
                volumeDto(id = 13, min = 3.0, pages = 10, pagesRead = 0, hasCover = true, chapters = listOf(sfv)),
                volumeDto(id = 14, min = 4.0, pages = 10, pagesRead = 0, hasCover = false, chapters = listOf(sfv)),
                volumeDto(id = 15, min = 5.0, pages = 10, pagesRead = 0, hasCover = true, chapters = listOf(chapterDto(number = "3"))),
            )

        val url = details(source).thumbnail_url!!

        assertTrue(url, url.startsWith("${fx.base}/api/Image/volume-cover?volumeId=12&apiKey=${fx.apiKey}&ts="))
        assertTrue(url.endsWith("&ts=2022-02-02T00:00:00"))
    }

    @Test
    fun `when everything is read the newest volume is used`() {
        val source =
            coverSource(
                0,
                volumeDto(id = 11, min = 1.0, pages = 10, pagesRead = 10, hasCover = true, chapters = listOf(sfv)),
                volumeDto(id = 12, min = 2.0, pages = 10, pagesRead = 10, hasCover = true, chapters = listOf(sfv)),
            )

        assertTrue(details(source).thumbnail_url!!.contains("volumeId=12"))
    }

    @Test
    fun `comic libraries use the chapter covers of unnumbered volumes`() {
        val source =
            coverSource(
                1,
                volumeDto(
                    id = 20,
                    min = UNNUMBERED_VOLUME,
                    chapters =
                        listOf(
                            chapterDto(id = 31, number = "2", pages = 5, pagesRead = 5, hasCover = true),
                            chapterDto(id = 32, number = "x", pages = 5, pagesRead = 0, hasCover = true),
                            chapterDto(id = 33, number = "4", hasCover = false),
                        ),
                ),
                volumeDto(id = 21, min = 3.0, hasCover = true, chapters = listOf(sfv)),
            )

        val url = details(source).thumbnail_url!!

        assertTrue(url, url.contains("chapter-cover?chapterId=32") && url.endsWith("&ts=2021-01-01T00:00:00"))
    }

    @Test
    fun `no usable cover means the static one`() {
        assertEquals(static, details(coverSource(0, volumeDto(id = 11, min = 1.0, hasCover = false, chapters = listOf(sfv)))).thumbnail_url)
    }

    @Test
    fun `a failing volume list means the static cover`() {
        fx.metadata()
        fx.json("GET", "/api/series/metadata", detailsJson())
        fx.json("GET", "/api/Series/volumes", "{}", code = 500)
        fx.prefs().edit().putBoolean("LastVolumeCover", true).commit()

        assertEquals(static, details(cachedSource()).thumbnail_url)
    }

    // --- reading lists ----------------------------------------------------------------------

    private fun readingList(
        id: Int = 3,
        title: String = "My List",
        promoted: Boolean = false,
        summary: String? = "Sum",
        startYear: Int = 0,
        endYear: Int = 0,
    ) = ReadingListDto(
        id = id,
        title = title,
        promoted = promoted,
        summary = summary,
        itemCount = 2,
        startingYear = startYear,
        startingMonth = 1,
        endingYear = endYear,
        endingMonth = 5,
        ownerUserName = "owner",
    )

    private fun readingListSource(vararg lists: ReadingListDto): Kavita {
        fx.json("POST", "/api/ReadingList/lists", testJson.encodeToString(lists.toList()))
        val source = fx.source()
        val filters = source.getFilterList()
        filters.filterIsInstance<SpecialListFilter>().single().state = 2
        runBlocking { source.getSearchManga(1, "", filters) }
        return source
    }

    private fun listManga(id: Int = 3) = manga("${fx.base}/api/ReadingList/items?readingListId=$id&source=readinglist")

    @Test
    fun `reading lists are listed with their dates and owner`() {
        fx.json("POST", "/api/ReadingList/lists", testJson.encodeToString(listOf(readingList(promoted = true, startYear = 2000, endYear = 2001), readingList(id = 4, title = "Future", startYear = 2000, endYear = 2999), readingList(id = 5, title = "Open", summary = null))))
        val source = fx.source()
        val filters = source.getFilterList()
        filters.filterIsInstance<SpecialListFilter>().single().state = 2

        val page = runBlocking { source.getSearchManga(1, "", filters) }

        assertEquals(listOf("🔺 My List", "Future", "Open"), page.mangas.map { it.title })
        assertEquals(listOf(SManga.PUBLISHING_FINISHED, SManga.ONGOING, SManga.COMPLETED), page.mangas.map { it.status })
        assertEquals("owner", page.mangas[0].author)
        assertEquals("2 items", page.mangas[0].artist)
        assertEquals("Reading List", page.mangas[2].description)
        assertEquals("${fx.base}/ReadingList/items?readingListId=3&source=readinglist", page.mangas[0].url)
    }

    @Test
    fun `a bad reading list answer gives an empty page`() {
        fx.json("POST", "/api/ReadingList/lists", """{"not":"a list"}""")
        val source = fx.source()
        val filters = source.getFilterList()
        filters.filterIsInstance<SpecialListFilter>().single().state = 2

        assertTrue(runBlocking { source.getSearchManga(1, "", filters) }.mangas.isEmpty())
    }

    @Test
    fun `reading list details show dates, genres and the owner count`() {
        val source = readingListSource(readingList(promoted = true, startYear = 2000, endYear = 2001))
        fx.json("GET", "/api/ReadingList/items", """[{"id":1,"order":0,"chapterId":5,"seriesId":7,"seriesName":"A","libraryName":"M","readingListId":3},{"id":2,"order":1,"chapterId":6,"seriesId":8,"seriesName":"B","libraryName":"M","readingListId":3}]""")
        fx.route("GET", "/api/series/metadata") { r ->
            if (r.requestUrl!!.queryParameter("seriesId") == "7") jsonResponse(detailsJson()) else jsonResponse("{}", 500)
        }

        val m = details(source, listManga())

        assertEquals("🔺 My List", m.title)
        assertEquals("2 items", m.artist)
        assertEquals("Sum", m.description)
        assertEquals(SManga.PUBLISHING_FINISHED, m.status)
        assertEquals("Starting: 2000-01, Ending: 2001-05, Reading List, Action, Full Color, Seinen".split(", ").sorted(), m.genre!!.split(", ").sorted())
        assertTrue(m.initialized)
        assertEquals("${fx.base}/api/image/readinglist-cover?readingListId=3&apiKey=${fx.apiKey}", m.thumbnail_url)
    }

    @Test
    fun `reading list details with grouped tags and no dates`() {
        val source = readingListSource(readingList(summary = null))
        fx.json("GET", "/api/ReadingList/items", "[]")
        fx.prefs().edit().putBoolean("GroupTags", true).commit()

        val m = details(source, listManga())

        assertEquals("Type: Reading List", m.genre)
        assertEquals("Reading List", m.description)
        assertEquals(SManga.COMPLETED, m.status)
    }

    @Test
    fun `grouped reading list genres are prefixed and a future end is ongoing`() {
        val source = readingListSource(readingList(startYear = 2000, endYear = 2999))
        fx.json("GET", "/api/ReadingList/items", """[{"id":1,"order":0,"chapterId":5,"seriesId":7,"seriesName":"A","libraryName":"M","readingListId":3}]""")
        fx.json("GET", "/api/series/metadata", detailsJson())
        fx.prefs().edit().putBoolean("GroupTags", true).commit()

        val m = details(source, listManga())

        assertTrue(m.genre!!.startsWith("Type: Reading List, Starting: 2000-01, Ending: 2999-05, Genres: Action"))
        assertEquals(SManga.ONGOING, m.status)
    }

    @Test
    fun `reading list details survive a failing items request`() {
        val source = readingListSource(readingList())
        fx.json("GET", "/api/ReadingList/items", "{}", code = 500)

        assertEquals("Reading List", details(source, listManga()).genre)
    }

    @Test
    fun `an unknown reading list is only marked as loaded`() {
        val source = readingListSource(readingList())

        val m = details(source, listManga(id = 99))

        assertTrue(m.initialized)
        assertEquals("", m.title)
    }

    // --- misc entry points ------------------------------------------------------------------

    @Test
    fun `get manga update fetches only what was asked for`() {
        fx.json("GET", "/api/series/metadata", detailsJson())
        fx.json("GET", "/api/Series/volumes", "[]")
        val source = cachedSource()
        val m = manga()
        val kept = emptyList<eu.kanade.tachiyomi.source.model.SChapter>()

        val none = runBlocking { source.getMangaUpdate(m, kept, false, false) }
        val both = runBlocking { source.getMangaUpdate(m, kept, true, true) }

        assertTrue(runBlocking { none.manga() } === m)
        assertTrue(runBlocking { none.chapters() } === kept)
        assertEquals("Berserk", runBlocking { both.manga() }.title)
    }

    @Test
    fun `web urls point at the library page of the series`() {
        fx.json("GET", "/api/series/metadata", detailsJson())
        val source = cachedSource()

        assertEquals("${fx.base}/library/1/series/7", source.getMangaUrl(manga("/Series/7")))
        assertEquals("${fx.base}/library/1/series/8", source.getMangaUrl(manga("/api/Series/8?x=1")))
        assertEquals("${fx.base}/lists/3", source.getMangaUrl(manga("/ReadingList/items?readingListId=3&source=readinglist")))
        assertEquals("/Series/nope", source.getMangaUrl(manga("/Series/nope")))
        assertEquals("/other/1", source.getMangaUrl(manga("/other/1")))
        assertEquals("/Chapter/5", source.getChapterUrl(SManga.create().let { eu.kanade.tachiyomi.source.model.SChapter.create().apply { url = "/Chapter/5?split=2" } }))
        assertEquals("${fx.base}/library/1/series/7", source.mangaDetailsRequest(manga()).url.toString().let { it }.let { _ -> source.getMangaUrl(manga()) })
        assertEquals("${fx.base}/library/1/series/7", source.mangaDetailsRequest(manga()).url.toString())
    }

    @Test
    fun `the source reports its features and ids`() {
        val source = fx.source()

        assertTrue(source.supportsLatest)
        assertTrue(source.supportsRelatedMangas)
        assertTrue(source.disableRelatedMangasBySearch)
        assertEquals(source.baseUrl, source.homeUrl)
        assertEquals("all", source.lang)
        assertTrue(source.id > 0)
        assertTrue(source.name.startsWith("Kavita ("))
        assertEquals(Filter.Header::class, source.getFilterList().filterIsInstance<Filter.Header>().first()::class)
    }
}
