package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.ReadingListItemDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

class KavitaChaptersTest {
    private val fx = Fixture()

    @Before
    fun clearToasts() = android.widget.Toast.shown.clear()

    @After
    fun tearDown() = fx.close()

    private val sfvChapter = chapterDto(id = 100, number = "-100000", min = -100000.0, pages = 20)

    private fun volumes(vararg v: VolumeDto) = fx.json("GET", "/api/Series/volumes", testJson.encodeToString(v.toList()))

    private fun seriesRoute(libraryId: Int = 1) = fx.json("GET", "/api/Series/7", testJson.encodeToString(series(7, "Berserk", libraryId = libraryId)))

    private fun metaRoute(
        genres: String = "[]",
        library: String = "Manga",
    ) = fx.json(
        "GET",
        "/api/series/metadata",
        """{"seriesId":7,"libraryName":"$library","summary":"s","genres":$genres,"tags":[]}""",
    )

    private fun chapters(
        source: Kavita,
        url: String = "${fx.base}/api/Series/7",
    ): List<SChapter> = runBlocking { source.getChapterList(SManga.create().apply { this.url = url }) }

    private val standard =
        arrayOf(
            volumeDto(id = 1, min = 1.0, chapters = listOf(sfvChapter), pages = 20),
            volumeDto(id = 2, min = 2.0, chapters = listOf(chapterDto(id = 21, number = "1"), chapterDto(id = 22, number = "2"))),
            volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"), chapterDto(id = 32, number = "11"))),
            volumeDto(id = 4, min = SPECIAL, chapters = listOf(chapterDto(id = 41, number = "0", min = SPECIAL, titleName = "Omake"))),
        )

    @Test
    fun `chapters come newest first with volumes and specials at the end`() {
        volumes(*standard)
        seriesRoute()
        metaRoute()
        val source = fx.source()

        val list = chapters(source)

        assertEquals(listOf("Chapter 11", "Chapter 10", "Volume 2 Chapter 02", "Volume 2 Chapter 01", "Volume 1", "Omake"), list.map { it.name })
        assertEquals(listOf("/Chapter/32", "/Chapter/31", "/Chapter/22", "/Chapter/21", "/Chapter/100", "/Chapter/41"), list.map { it.url })
        assertNull(list.last().number)
        assertEquals("Volume", list[4].scanlator)
    }

    @Test
    fun `the migration notice is shown once`() {
        volumes()
        seriesRoute()
        metaRoute()
        val source = fx.source()

        chapters(source)
        chapters(source)

        assertEquals(1, android.widget.Toast.shown.count { it.contains("pull-to-refresh") })
        assertTrue(fx.app.stores.values.any { it.getBoolean("shown_fix_toast", false) })
    }

    @Test
    fun `the series name comes from the cache or from the server`() {
        volumes(volumeDto(id = 2, min = 2.0, chapters = listOf(chapterDto(id = 21, number = "1"))))
        metaRoute()
        seriesRoute()
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(7, "Berserk")) }
        val source = fx.source()

        val fromServer = chapters(source)
        runBlocking { source.getPopularManga(1) }
        val fromCache = chapters(source)

        assertEquals(fromServer.map { it.name }, fromCache.map { it.name })
    }

    @Test
    fun `a missing series still gives chapters`() {
        volumes(volumeDto(id = 2, min = 2.0, chapters = listOf(chapterDto(id = 21, number = "1"))))
        metaRoute()
        fx.json("GET", "/api/Series/7", "{}", code = 500)

        val list = chapters(fx.source())

        assertEquals(1, list.size)
    }

    @Test
    fun `webtoon genres rename chapters and volumes`() {
        volumes(
            volumeDto(id = 1, min = 1.0, chapters = listOf(sfvChapter), pages = 20),
            volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))),
        )
        seriesRoute()
        metaRoute(genres = """[{"id":1,"title":"Webtoon"}]""")

        val list = chapters(fx.source())

        assertEquals(listOf("Episode 10", "Season 1"), list.map { it.name })
        assertEquals("Season", list[1].scanlator)
    }

    @Test
    fun `the library name decides webtoons when the metadata has none`() {
        volumes(volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))))
        fx.json("GET", "/api/Series/7", testJson.encodeToString(series(7, "Berserk", library = "My Webtoons")))
        fx.json("GET", "/api/series/metadata", """{"seriesId":7,"summary":"s"}""")
        fx.prefs().edit().putBoolean("GroupTags", false).commit()

        assertEquals(listOf("Episode 10"), chapters(fx.source()).map { it.name })
    }

    @Test
    fun `a failing metadata request means not a webtoon`() {
        volumes(volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))))
        seriesRoute()
        fx.json("GET", "/api/series/metadata", "{}", code = 500)

        assertEquals(listOf("Chapter 10"), chapters(fx.source()).map { it.name })
    }

    @Test
    fun `the library name falls back to the cached series, then to the server`() {
        volumes(volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))))
        fx.json("GET", "/api/series/metadata", """{"seriesId":7,"summary":"s"}""")
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(7, "Berserk", library = "Webtoon Lib")) }
        val source = fx.source()
        runBlocking { source.getPopularManga(1) }

        assertEquals(listOf("Episode 10"), chapters(source).map { it.name })
    }

    @Test
    fun `the library name is looked up on the server as a last resort and may fail`() {
        volumes(volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))))
        fx.json("GET", "/api/series/metadata", """{"seriesId":7,"summary":"s"}""")
        seriesRoute()

        assertEquals(listOf("Chapter 10"), chapters(fx.source()).map { it.name })
    }

    @Test
    fun `comic libraries name unnumbered chapters as issues`() {
        fx.metadata(libraries = """[{"id":1,"name":"Comics","type":1}]""")
        volumes(volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))))
        seriesRoute()
        metaRoute()
        val source = fx.source()
        fx.awaitMetadata()

        assertEquals(listOf("Issue #010"), chapters(source).map { it.name })
    }

    @Test
    fun `the library type is fetched when the metadata does not know the library`() {
        volumes(volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))))
        seriesRoute(libraryId = 5)
        metaRoute()
        fx.json("GET", "/api/Library/5", """{"id":5,"name":"Comics","type":1}""")
        val source = fx.source()

        assertEquals(listOf("Issue #010"), chapters(source).map { it.name })
        chapters(source)
        assertEquals("the type is cached", 1, fx.requestsTo("/api/Library/5").size)
    }

    @Test
    fun `an unknown library type is treated as manga`() {
        volumes(volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))))
        seriesRoute(libraryId = 5)
        metaRoute()
        fx.json("GET", "/api/Library/5", """{"id":5,"name":"Odd","type":99}""")

        assertEquals(listOf("Chapter 10"), chapters(fx.source()).map { it.name })
    }

    @Test
    fun `a failing library lookup is treated as manga`() {
        volumes(volumeDto(id = 3, min = UNNUMBERED_VOLUME, chapters = listOf(chapterDto(id = 31, number = "10"))))
        seriesRoute(libraryId = 5)
        metaRoute()

        assertEquals(listOf("Chapter 10"), chapters(fx.source()).map { it.name })
    }

    @Test
    fun `an unreadable volume list is reported`() {
        fx.json("GET", "/api/Series/volumes", """{"not":"a list"}""")
        seriesRoute()
        metaRoute()
        val source = fx.source()

        val e = runCatching { chapters(source) }.exceptionOrNull()

        assertTrue(e is IOException)
        assertEquals(source.intl["version_exceptions_chapters_parse"], e!!.message)
    }

    @Test
    fun `the release date is used when asked for`() {
        volumes(volumeDto(id = 2, min = 2.0, chapters = listOf(chapterDto(id = 21, number = "1", releaseDate = "2021-05-06T07:08:09"))))
        seriesRoute()
        metaRoute()
        fx.prefs().edit().putBoolean("ReleaseDate", true).putString("chapterTitleFormat", "Ch \$No").putString("scanlatorFormat", "\$SeriesName").commit()

        val c = chapters(fx.source()).single()

        assertEquals(KavitaHelper().parseDateSafe("2021-05-06T07:08:09"), c.date_upload)
        assertEquals("Ch 01", c.name)
        assertEquals("​Berserk", c.scanlator)
    }

    // --- reading list items -----------------------------------------------------------------

    private fun item(
        order: Int,
        chapterId: Int? = null,
        volumeId: Int? = null,
        volumeNumber: String? = null,
        chapterNumber: String? = null,
        titleName: String? = null,
        seriesId: Int = 7,
        releaseDate: String? = null,
    ) = ReadingListItemDto(
        id = order,
        order = order,
        chapterId = chapterId,
        seriesId = seriesId,
        seriesName = "Berserk",
        chapterNumber = chapterNumber,
        volumeNumber = volumeNumber,
        chapterTitleName = titleName,
        volumeId = volumeId,
        releaseDate = releaseDate,
        libraryName = "Manga",
        readingListId = 3,
    )

    private fun listChapters(
        vararg items: ReadingListItemDto,
        prefs: (android.content.SharedPreferences.Editor) -> Unit = {},
    ): List<SChapter> {
        fx.json("GET", "/api/ReadingList/items", testJson.encodeToString(items.toList()))
        fx.prefs().edit().also(prefs).commit()
        return chapters(fx.source(), "${fx.base}/api/ReadingList/items?readingListId=3&source=readinglist")
    }

    @Test
    fun `reading list items are named by what they are`() {
        seriesRoute()
        metaRoute()
        val list =
            listChapters(
                item(0, chapterId = 5, chapterNumber = "5"),
                item(1, chapterId = 6, chapterNumber = "6", titleName = "Boss"),
                item(2, volumeId = 8, volumeNumber = "2", chapterNumber = "-100000"),
                item(3, volumeId = 9, volumeNumber = "3", chapterNumber = "-100000", titleName = "Deluxe"),
                item(4, volumeId = 10, volumeNumber = "4", chapterNumber = "7"),
                item(5, volumeId = 11, volumeNumber = "5", chapterNumber = "8", titleName = "Named"),
                item(6, volumeId = 12, volumeNumber = "-100000", chapterNumber = "9"),
                item(7),
                item(8, titleName = "Extra"),
            )

        assertEquals(
            listOf("1. Chapter 05", "2. 06 - Boss", "3. Volume 2", "4. v3 - Deluxe", "5. Vol. 4 Ch. 07", "6. 08 - Named", "7. Chapter 09", "8. Item 8", "9. Extra"),
            list.map { it.name },
        )
        assertEquals(
            listOf(
                "/Chapter/5?readingListId=3&seriesId=7&chapterId=5",
                "/Chapter/6?readingListId=3&seriesId=7&chapterId=6",
                "/Volume/8?readingListId=3&seriesId=7&volumeId=8",
                "/Volume/9?readingListId=3&seriesId=7&volumeId=9",
                "/Volume/10?readingListId=3&seriesId=7&volumeId=10",
                "/Volume/11?readingListId=3&seriesId=7&volumeId=11",
                "/Volume/12?readingListId=3&seriesId=7&volumeId=12",
                "/Series/7?readingListId=3&seriesId=7&order=7",
                "/Series/7?readingListId=3&seriesId=7&order=8",
            ),
            list.map { it.url },
        )
        assertEquals(list.indices.map { it.toFloat() }, list.map { it.chapter_number })
        assertTrue(list.all { it.scanlator == "Berserk" })
    }

    @Test
    fun `comic and webtoon reading lists use their own words`() {
        fx.metadata(libraries = """[{"id":1,"name":"Comics","type":1}]""")
        seriesRoute()
        metaRoute()
        val source = fx.source()
        fx.awaitMetadata()
        fx.json(
            "GET",
            "/api/ReadingList/items",
            testJson.encodeToString(listOf(item(0, chapterId = 5, chapterNumber = "5"), item(1, chapterId = 6, chapterNumber = "6", titleName = "Boss"), item(2, volumeId = 12, volumeNumber = "-100000", chapterNumber = "9"), item(3, chapterId = 7, chapterNumber = "abc"))),
        )

        val list = chapters(source, "${fx.base}/api/ReadingList/items?readingListId=3&source=readinglist")

        assertEquals(listOf("1. Issue #005", "2. Boss (#006)", "3. Issue #009", "4. Issue #abc"), list.map { it.name })
    }

    @Test
    fun `a webtoon reading list says episode`() {
        seriesRoute()
        metaRoute(genres = """[{"id":1,"title":"Webtoon"}]""")

        val list = listChapters(item(0, chapterId = 5, chapterNumber = "5"), item(1, chapterId = 6))

        assertEquals("1. Episode 05", list[0].name)
        assertEquals("2. Item 2", list[1].name)
    }

    @Test
    fun `the release date of an item is used when asked for`() {
        seriesRoute()
        metaRoute()

        val on = listChapters(item(0, chapterId = 5, chapterNumber = "5", releaseDate = "2021-05-06T07:08:09")) { it.putBoolean("RdDate", true) }

        assertEquals(KavitaHelper().parseDateSafe("2021-05-06T07:08:09"), on.single().date_upload)
    }

    @Test
    fun `an empty reading list or a broken metadata request still lists items`() {
        fx.json("GET", "/api/series/metadata", "{}", code = 500)
        seriesRoute()

        val list = listChapters(item(0, chapterId = 5, chapterNumber = "5", releaseDate = "2021-05-06T07:08:09"))

        assertEquals(0L, list.single().date_upload)
        assertFalse(list.isEmpty())
        assertTrue(listChapters().isEmpty())
    }

    @Test
    fun `reading list items find their library through the server when needed`() {
        fx.json("GET", "/api/series/metadata", """{"seriesId":7,"summary":"s"}""")
        fx.json("GET", "/api/Series/7", testJson.encodeToString(series(7, "Berserk", library = "Webtoons")))

        val list = listChapters(item(0, chapterId = 5, chapterNumber = "5"))

        assertEquals("1. Episode 05", list.single().name)
    }

    @Test
    fun `reading list items find their library in the cache`() {
        fx.json("GET", "/api/series/metadata", """{"seriesId":7,"summary":"s"}""")
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(7, "Berserk", library = "Webtoons")) }
        fx.json("GET", "/api/ReadingList/items", testJson.encodeToString(listOf(item(0, chapterId = 5, chapterNumber = "5"))))
        val source = fx.source()
        runBlocking { source.getPopularManga(1) }

        val list = chapters(source, "${fx.base}/api/ReadingList/items?readingListId=3&source=readinglist")

        assertEquals("1. Episode 05", list.single().name)
    }

    @Test
    fun `the chapter list is also reachable through the update call`() {
        volumes(standard[1])
        seriesRoute()
        metaRoute()
        val source = fx.source()

        val update = runBlocking { source.getMangaUpdate(SManga.create().apply { url = "${fx.base}/api/Series/7" }, emptyList(), false, true) }

        assertEquals(2, runBlocking { update.chapters() }.size)
    }

    @Test
    fun `chapter dto helpers know their covers and file counts`() {
        val c: ChapterDto = chapterDto(hasCover = null).copy(coverImage = "x.png")
        assertTrue(c.hasCover)
        assertEquals(0, c.fileCount)
        assertEquals(2, chapterDto(files = listOf(fileDto(), fileDto())).fileCount)
        assertFalse(volumeDto(hasCover = null).hasCover)
        assertTrue(volumeDto().copy(coverImage = "v.png").hasCover)
    }
}
