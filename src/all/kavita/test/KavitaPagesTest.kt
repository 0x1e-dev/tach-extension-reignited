package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class KavitaPagesTest {
    private val fx = Fixture()

    @After
    fun tearDown() = fx.close()

    private fun pages(
        url: String,
        scanlator: String? = null,
    ): List<Page> =
        runBlocking {
            fx.source().getPageList(
                SChapter.create().apply {
                    this.url = url
                    this.scanlator = scanlator
                },
            )
        }

    private fun image(
        chapterId: Int,
        page: Int,
    ) = "${fx.base}/api/Reader/image?chapterId=$chapterId&page=$page&extractPdf=true&apiKey=${fx.apiKey}"

    private fun chapterRoute(
        id: Int,
        pageCount: Int,
    ) = fx.route("GET", "/api/Chapter") { r ->
        if (r.requestUrl!!.queryParameter("chapterId") == id.toString()) {
            jsonResponse(testJson.encodeToString(chapterDto(id = id, pages = pageCount)))
        } else {
            jsonResponse("{}", 404)
        }
    }

    @Test
    fun `a chapter has one image per page`() {
        chapterRoute(12, 3)

        val list = pages("/Chapter/12")

        assertEquals((0..2).map { image(12, it) }, list.map { it.imageUrl })
        assertEquals(image(12, 1), list[1].imageUrl)
    }

    @Test
    fun `old chapter urls and split markers still work`() {
        chapterRoute(12, 2)

        assertEquals(2, pages("chapter_12_x").size)
        assertEquals(2, pages("/Chapter/12?split=2").size)
    }

    @Test
    fun `an unreadable chapter falls back to the page count in the scanlator`() {
        fx.json("GET", "/api/Chapter", "{broken")

        val list = pages("/Chapter/12", scanlator = "4 pages")

        assertEquals(4, list.size)
        assertEquals(image(12, 3), list.last().imageUrl)
    }

    @Test
    fun `a failing server falls back too`() {
        fx.json("GET", "/api/Chapter", "{}", code = 500)

        assertEquals(1, pages("/Chapter/12").size)
    }

    @Test
    fun `an url that is neither a chapter nor a volume falls back`() {
        val list = pages("garbage", scanlator = "2")

        assertEquals(2, list.size)
    }

    @Test
    fun `old volume urls give the pages of the volume`() {
        val first = chapterDto(id = 21, number = "1", pages = 3)
        val second = chapterDto(id = 22, number = "2", pages = 2)
        fx.json("GET", "/api/Volume/5", testJson.encodeToString(volumeDto(id = 5, chapters = listOf(first, second))))

        val viaVolume = pages("volume_5_x")
        val viaPath = pages("/Volume/5?x=1")

        // Both chapters of the volume are in it: 3 + 2 distinct images.
        assertEquals(5, viaVolume.map { it.imageUrl }.toSet().size)
        assertEquals(viaVolume.map { it.imageUrl }, viaPath.map { it.imageUrl })
        assertTrue(viaVolume.any { it.imageUrl == image(22, 1) })
    }

    @Test
    fun `a volume without chapters falls back`() {
        fx.json("GET", "/api/Volume/5", testJson.encodeToString(volumeDto(id = 5, chapters = emptyList())))

        assertEquals(1, pages("/Volume/5").size)
    }

    // --- reading list items -----------------------------------------------------------------

    private fun items(vararg json: String) = fx.json("GET", "/api/ReadingList/items", "[${json.joinToString(",")}]")

    private fun item(
        chapterId: Int?,
        volumeId: Int? = null,
        seriesId: Int = 7,
    ) = """{"id":1,"order":0,"chapterId":${chapterId ?: "null"},"volumeId":${volumeId ?: "null"},"seriesId":$seriesId,"seriesName":"S","libraryName":"M","readingListId":3}"""

    @Test
    fun `a reading list chapter is found by its ids`() {
        items(item(5), item(6))
        chapterRoute(5, 2)

        val list = pages("/Chapter/5?readingListId=3&seriesId=7&chapterId=5")

        assertEquals(listOf(image(5, 0), image(5, 1)), list.map { it.imageUrl })
    }

    @Test
    fun `a reading list volume is opened through its first chapter`() {
        items(item(null, volumeId = 9))
        fx.json("GET", "/api/Volume/9", testJson.encodeToString(volumeDto(id = 9, chapters = listOf(chapterDto(id = 55, pages = 3)))))
        chapterRoute(55, 3)

        val list = pages("/Volume/9?readingListId=3&seriesId=7&volumeId=9")

        assertEquals(3, list.size)
        assertEquals(image(55, 0), list.first().imageUrl)
    }

    @Test
    fun `reading list problems are reported, not hidden`() {
        items(item(5))

        fun fails(url: String): String? = runCatching { pages(url) }.exceptionOrNull().also { assertTrue(it is IOException) }?.message

        assertEquals("Invalid reading list item URL", fails("/Chapter/5?readingListId=3&chapterId=5"))
        assertEquals("Invalid reading list item URL", fails("/Chapter/5?readingListId=x&seriesId=7&chapterId=5"))
        assertEquals("Item not found in reading list", fails("/Chapter/6?readingListId=3&seriesId=7&chapterId=6"))
        assertEquals("Item not found in reading list", fails("/Chapter/6?readingListId=3&seriesId=7"))
        assertEquals("Item not found in reading list", fails("/Volume/6?readingListId=3&seriesId=8&volumeId=6"))
    }

    @Test
    fun `a reading list item that is neither chapter nor volume is invalid`() {
        items(item(null, volumeId = null))
        val source = fx.source()

        val e = runCatching { runBlocking { source.getPageList(SChapter.create().apply { url = "/Chapter/1?readingListId=3&seriesId=7&chapterId=" }) } }.exceptionOrNull()

        assertTrue(e is IOException)
    }

    @Test
    fun `a reading list volume without chapters is reported`() {
        items(item(null, volumeId = 9))
        fx.json("GET", "/api/Volume/9", testJson.encodeToString(volumeDto(id = 9, chapters = emptyList())))
        val source = fx.source()

        val e = runCatching { runBlocking { source.getPageList(SChapter.create().apply { url = "/Volume/9?readingListId=3&seriesId=7&volumeId=9" }) } }.exceptionOrNull()

        assertEquals(source.intl["error_no_chapters_found"], e!!.message)
    }

    @Test
    fun `image urls are used as they are`() {
        val source = fx.source()

        assertEquals("u", runBlocking { source.getImageUrl(Page(0, imageUrl = "u")) })
        assertEquals("", runBlocking { source.getImageUrl(Page(0)) })
    }
}
