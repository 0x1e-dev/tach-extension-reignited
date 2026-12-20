package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** What the other test classes leave out: cancellation, dead code, odd stored settings. */
class KavitaGapsTest {
    private val fx = Fixture()

    @After
    fun tearDown() = fx.close()

    private fun manga(url: String) = SManga.create().apply { this.url = url }

    private fun chapter(url: String) = SChapter.create().apply { this.url = url }

    private inline fun <reified R> call(
        source: Kavita,
        name: String,
        vararg args: Any?,
    ): R? {
        val method = Kavita::class.java.declaredMethods.first { it.name == name && it.parameterCount == args.size }.apply { isAccessible = true }
        return try {
            method.invoke(source, *args) as R?
        } catch (e: InvocationTargetException) {
            throw e.targetException
        }
    }

    private fun response(
        code: Int,
        body: String,
        url: String = "http://localhost/api/Series/1",
    ): Response =
        Response
            .Builder()
            .request(Request.Builder().url(url).build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("x")
            .body(body.toResponseBody())
            .build()

    // --- http errors ------------------------------------------------------------------------

    private fun logged(text: String) = android.util.Log.lines.any { it.contains(text) }

    @Test
    fun `every known http error has its own message in the log`() {
        listOf(400, 401, 403, 404, 429, 500, 502, 503, 418).forEach { code ->
            fx.metadata()
            fx.json("GET", "/api/Metadata/genres", "{}", code = code)
            val source = fx.source()
            fx.awaitMetadata()
            val expected = if (code == 418) "HTTP error 418: HTTP error 418" else "HTTP error $code: ${source.intl["http_errors_$code"]}"

            waitFor { logged(expected) }
            fx.sources.clear()
            source.cleanup()
        }
    }

    @Test
    fun `an empty body is logged as such`() {
        fx.metadata()
        fx.json("GET", "/api/Metadata/genres", "")
        fx.source()
        fx.awaitMetadata()

        waitFor { logged("Empty body for:") }
    }

    // --- urls -------------------------------------------------------------------------------

    @Test
    fun `web urls use the library of a cached series`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(7, "Berserk", libraryId = 5)) }
        val source = fx.source()
        runBlocking { source.getPopularManga(1) }

        assertEquals("${fx.base}/library/5/series/7", source.getMangaUrl(manga("/series/7")))
        assertEquals("${fx.base}/library/1/series/8", source.getMangaUrl(manga("/Series/8")))
    }

    @Test
    fun `a url that cannot be read falls back to itself`() {
        val source = fx.source()
        var reads = 0
        val tricky =
            object : SManga by SManga.create() {
                override var url: String
                    get() = if (reads++ == 0) error("boom") else "/x"
                    set(_) {}
            }

        assertEquals("/x", source.getMangaUrl(tricky))
    }

    // --- dead code kept for the library API ---------------------------------------------------

    @Test
    fun `the unused parse hooks behave`() {
        val source = fx.source()
        val series = testJson.encodeToString(listOf(series(1, "One", library = "Manga"), series(2, "Two", library = "Comics")))

        assertEquals(2, call<eu.kanade.tachiyomi.source.model.MangasPage>(source, "searchMangaParse", response(200, series))!!.mangas.size)
        fx.prefs().edit().putStringSet("allowedLibrariesSearch", setOf("Comics")).commit()
        assertEquals(listOf("Two"), call<eu.kanade.tachiyomi.source.model.MangasPage>(source, "searchMangaParse", response(200, series))!!.mangas.map { it.title })
        assertTrue(runCatching { call<Any>(source, "searchMangaParse", response(200, "{}")) }.exceptionOrNull() is IOException)
        assertEquals("", call<String>(source, "imageUrlParse", response(200, "")))
        assertTrue(runCatching { call<Any>(source, "latestUpdatesParse", response(200, "")) }.exceptionOrNull() is UnsupportedOperationException)
        assertTrue(runCatching { call<Any>(source, "pageListParse", response(200, "")) }.exceptionOrNull() is UnsupportedOperationException)
        assertEquals(source.baseUrl, call<String>(source, "getHomeUrl"))
    }

    @Test
    fun `the feed allow list goes to the server and still filters what comes back`() {
        fx.metadata(libraries = """[{"id":4,"name":"Manga","type":0},{"id":5,"name":"Comics","type":1}]""")
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(7, "Berserk", library = "Manga"), series(8, "Other", library = "Comics")) }
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Manga")).commit()
        val source = fx.source()

        val page = runBlocking { source.getPopularManga(1) }

        assertEquals(listOf("Berserk"), page.mangas.map { it.title })
        assertTrue(fx.requestsTo("/api/series/all-v2").last().bodyText().contains("\"value\":\"4\""))
    }

    @Test
    fun `an allow list that matches no known library is left to the client filter`() {
        fx.metadata(libraries = """[{"id":4,"name":"Manga","type":0}]""")
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(7, "Berserk", library = "Manga")) }
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Gone")).commit()
        val source = fx.source()

        val page = runBlocking { source.getPopularManga(1) }

        assertTrue(page.mangas.isEmpty())
        assertFalse(fx.requestsTo("/api/series/all-v2").last().bodyText().contains("\"field\":19"))
    }

    @Test
    fun `suggestions find their library in the cache of the feed`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(8, "Cached", library = "Manga")) }
        fx.json("GET", "/api/Series/all-related", """{"sourceSeriesId":7,"sequels":[{"id":8,"name":"Cached","libraryId":1,"format":1}],"prequels":[],"others":[]}""")
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Manga")).commit()
        val source = fx.source()
        runBlocking { source.getPopularManga(1) }
        var titles = emptyList<String>()

        runBlocking { source.getRelatedMangaList(manga("${fx.base}/api/Series/7"), { throw it }) { (_, list), _ -> titles = list.map { it.title } } }

        assertEquals(listOf("[Sequel] Cached"), titles)
    }

    // --- stored settings --------------------------------------------------------------------

    @Test
    fun `a trailing slash on the stored address is ignored`() {
        fx.metadata()
        fx.configure()
        fx.prefs().edit().putString("Address", fx.address + "/").commit()
        val source = Kavita("1").also { fx.sources += it }

        fx.awaitMetadata()

        assertTrue(source.getFilterList().isNotEmpty())
    }

    @Test
    fun `another source with an unreadable api url is no duplicate`() {
        val first = fx.source("1")
        fx.prefs("2").edit().putString("APIURL", "not a url").commit()
        val pref = androidx.preference.PreferenceScreen().also { first.setupPreferenceScreen(it) }.preferences.first { it.key == "Address" }

        assertFalse(pref.userChanges("${fx.base}/api/opds/new-key"))

        assertEquals(android.widget.Toast.shown.toString(), "${fx.base}/api/opds/new-key", fx.prefs().getString("Address", null))
    }

    @Test
    fun `an address whose host cannot be parsed is explained`() {
        val source = fx.source()
        val pref = androidx.preference.PreferenceScreen().also { source.setupPreferenceScreen(it) }.preferences.first { it.key == "Address" }

        assertFalse(pref.userChanges("http://exa mple/api/opds/key"))

        assertTrue(android.widget.Toast.shown.any { it.startsWith(source.intl["login_errors_invalid_url"]) })
    }

    @Test
    fun `an address without a message falls back to the generic one`() {
        val source = fx.source()
        val pref = androidx.preference.PreferenceScreen().also { source.setupPreferenceScreen(it) }.preferences.first { it.key == "Address" }

        assertFalse(pref.userChanges("${fx.base}/nothing"))

        assertTrue(android.widget.Toast.shown.any { it.contains(source.intl["pref_opds_badformed_url"]) })
    }

    @Test
    fun `setting up a login needs an address`() {
        val source = fx.source(configured = false)

        val e = runCatching { call<Unit>(source, "setupLogin", "") }.exceptionOrNull()

        assertEquals(source.intl["pref_opds_must_setup_address"], e!!.message)
    }

    @Test
    fun `a login without a token is reported`() {
        fx.json("POST", "/api/Plugin/authenticate", """{"username":"u","token":""}""")
        val source = fx.source()

        val e = runCatching { runBlocking { source.getPopularManga(1) } }.exceptionOrNull()

        assertEquals(source.intl["login_errors_header_token_empty"], e!!.message)
    }

    @Test
    fun `a token for another server is never sent`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1, "One")) }
        fx.metadata()
        val source = fx.source()
        fx.awaitMetadata()
        Kavita::class.java.getDeclaredField("tokenApiUrl").apply { isAccessible = true }.set(source, "http://127.0.0.1:1/api")

        val e = runCatching { runBlocking { source.getPopularManga(1) } }.exceptionOrNull()

        assertEquals(source.intl["login_errors_settings_changed"], e!!.message)
    }

    @Test
    fun `sources can be made without a suffix and exceptions without a message`() {
        val source = Kavita()

        assertTrue(source.name.startsWith("Kavita ("))
        source.cleanup()
        assertNull(Kavita.LoginErrorException().message)
        assertNull(Kavita.EmptyRequestBody().message)
        assertNull(Kavita.LoadingFilterFailed().message)
    }

    @Test
    fun `latin american spanish uses the spanish texts`() {
        val old = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("es-419"))
            val source = fx.source()

            assertTrue(source.intl["restartapp_settings"].isNotEmpty())
        } finally {
            Locale.setDefault(old)
        }
    }

    // --- cancellation -----------------------------------------------------------------------

    private fun cancelDuring(
        path: String,
        method: String = "GET",
        call: suspend () -> Unit,
    ) {
        val gate = CountDownLatch(1)
        fx.route(method, path) {
            gate.await(10, TimeUnit.SECONDS)
            jsonResponse("{}", 500)
        }
        try {
            runBlocking {
                val job = launch(Dispatchers.IO) { call() }
                waitFor { fx.requestsTo(path).isNotEmpty() }
                job.cancelAndJoin()
                assertTrue(job.isCancelled)
            }
        } finally {
            gate.countDown()
        }
    }

    private val details = """{"seriesId":7,"libraryName":"Manga","libraryId":1,"summary":"s","genres":[],"tags":[],"publicationStatus":0,"ratings":[]}"""

    private fun seriesPlumbing() {
        fx.json("GET", "/api/series/metadata", details)
        fx.json("GET", "/api/Series/7", testJson.encodeToString(series(7, "Berserk")))
    }

    @Test
    fun `cancelling while the rating is fetched stops the details`() {
        seriesPlumbing()
        val source = fx.source()

        cancelDuring("/api/Metadata/series-detail-plus") { source.getMangaDetails(manga("${fx.base}/api/Series/7")) }
    }

    @Test
    fun `cancelling while the covers are fetched stops the details`() {
        seriesPlumbing()
        fx.json("GET", "/api/Metadata/series-detail-plus", "{}", code = 404)
        fx.prefs().edit().putBoolean("LastVolumeCover", true).commit()
        val source = fx.source()

        cancelDuring("/api/Series/volumes") { source.getMangaDetails(manga("${fx.base}/api/Series/7")) }
    }

    @Test
    fun `cancelling while the library type is looked up stops the chapter list`() {
        fx.json("GET", "/api/Series/volumes", "[]")
        val source = fx.source()

        cancelDuring("/api/Series/7") { source.getChapterList(manga("${fx.base}/api/Series/7")) }
    }

    @Test
    fun `cancelling while related titles load stops them`() {
        val source = fx.source()

        cancelDuring("/api/Series/all-related") { source.getRelatedMangaList(manga("${fx.base}/api/Series/7"), {}) { _, _ -> } }
    }

    @Test
    fun `cancelling while the series of a reading list load stops the related titles`() {
        fx.json("GET", "/api/ReadingList/items", """[{"id":1,"order":0,"chapterId":5,"seriesId":8,"seriesName":"A","libraryName":"M","readingListId":3}]""")
        val source = fx.source()

        cancelDuring("/api/Series/8") { source.getRelatedMangaList(manga("${fx.base}/api/ReadingList/items?readingListId=3&source=readinglist"), {}) { _, _ -> } }
    }

    @Test
    fun `cancelling while a page count loads stops the page list`() {
        val source = fx.source()

        cancelDuring("/api/Chapter") { source.getPageList(chapter("/Chapter/12")) }
    }

    @Test
    fun `cancelling while reading list items load stops the page list`() {
        val source = fx.source()

        cancelDuring("/api/ReadingList/items") { source.getPageList(chapter("/Chapter/5?readingListId=3&seriesId=7&chapterId=5")) }
    }

    @Test
    fun `closing the source while the server info loads is not an error`() {
        fx.metadata()
        val gate = CountDownLatch(1)
        fx.route("GET", "/api/Server/server-info-slim") {
            gate.await(10, TimeUnit.SECONDS)
            jsonResponse("{}", 500)
        }
        val source = fx.source()

        try {
            waitFor { fx.requestsTo("/api/Server/server-info-slim").isNotEmpty() }
            source.cleanup()
        } finally {
            gate.countDown()
        }
    }

    // --- settings that change while data loads ----------------------------------------------

    @Test
    fun `a metadata load that outlives a settings change is dropped`() {
        fx.metadata(genres = """[{"id":1,"title":"Action"}]""")
        val gate = CountDownLatch(1)
        fx.route("GET", "/api/Metadata/genres") {
            gate.await(10, TimeUnit.SECONDS)
            jsonResponse("""[{"id":1,"title":"Old"}]""")
        }
        val source = fx.source()
        waitFor { fx.requestsTo("/api/Metadata/genres").isNotEmpty() }
        val pref = androidx.preference.PreferenceScreen().also { source.setupPreferenceScreen(it) }.preferences.first { it.key == "Address" }

        pref.userChanges("${fx.base}/api/opds/other-key")
        gate.countDown()

        waitFor { fx.requestsTo("/api/Server/server-info-slim").isNotEmpty() }
        fx.json("GET", "/api/Metadata/genres", """[{"id":1,"title":"Action"}]""")
        assertFalse(source.getFilterList().toString().contains("Old"))
    }

    @Test
    fun `chapter pages stay plain when no page count is known`() {
        val source = fx.source()
        fx.json("GET", "/api/Chapter", "{}", code = 500)

        val pages: List<Page> = runBlocking { source.getPageList(chapter("garbage")) }

        assertEquals(1, pages.size)
    }
}
