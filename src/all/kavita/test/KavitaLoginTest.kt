package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.network.GET
import kotlinx.coroutines.runBlocking
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.lang.reflect.InvocationTargetException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class KavitaLoginTest {
    private val fx = Fixture()

    @After
    fun tearDown() = fx.close()

    private fun popular(source: Kavita): Throwable? = runCatching { runBlocking { source.getPopularManga(1) } }.exceptionOrNull()

    private fun redirectTo(location: String?) = MockResponse().setResponseCode(307).apply { if (location != null) addHeader("Location", location) }

    private fun authAttempts() = fx.requestsTo("/api/Plugin/authenticate").size

    @Test
    fun `a rejected login names the http status`() {
        fx.route("POST", "/api/Plugin/authenticate") { jsonResponse("denied", 401) }
        val source = fx.source()

        val e = popular(source)

        assertTrue(e is IOException)
        assertTrue(e!!.message, e.message!!.contains(source.intl["login_errors_failed_login"]) && e.message!!.contains("HTTP 401"))
    }

    @Test
    fun `an unreadable token answer is reported as a version problem`() {
        fx.json("POST", "/api/Plugin/authenticate", "{not json")
        val source = fx.source()

        assertEquals(source.intl["login_errors_parse_tokendto"], popular(source)!!.message)
    }

    @Test
    fun `a redirect to the corrected api url is followed and remembered`() {
        fx.route("POST", "/api/Plugin/authenticate") { redirectTo("/kavita/api/Plugin/authenticate") }
        fx.json("POST", "/kavita/api/Plugin/authenticate", """{"username":"u","token":"jwt-2"}""")
        val source = fx.source()

        // the login itself works; the follow-up requests then go to the corrected address
        assertNotNull(popular(source))

        assertEquals("${fx.base}/kavita/api", fx.prefs().getString("APIURL", null))
        assertEquals("${fx.base}/kavita", fx.prefs().getString("BASEURL", null))
        assertEquals("${fx.base}/kavita/api/opds/${fx.apiKey}", fx.prefs().getString("Address", null))
    }

    @Test
    fun `redirect problems are explained without the key`() {
        val source = fx.source()
        val cases =
            listOf(
                null,
                "/other",
                "/x/Plugin/authenticate",
                "http://elsewhere.invalid/api/Plugin/authenticate",
            )
        cases.forEach { location ->
            fx.route("POST", "/api/Plugin/authenticate") { redirectTo(location) }
            val e = popular(source)
            assertTrue("$location -> $e", e!!.message!!.contains(source.intl["login_errors_redirected"]))
            assertFalse(e.message!!.contains(fx.apiKey))
        }
    }

    @Test
    fun `a second redirect is refused`() {
        fx.route("POST", "/api/Plugin/authenticate") { redirectTo("/kavita/api/Plugin/authenticate") }
        fx.route("POST", "/kavita/api/Plugin/authenticate") { redirectTo("/again/api/Plugin/authenticate") }
        val source = fx.source()

        val e = popular(source)

        assertTrue(e!!.message!!.contains(source.intl["login_errors_redirected"]))
        assertNull("nothing is remembered from a failed attempt", fx.prefs().getString("APIURL", null)?.takeIf { it.contains("kavita") })
    }

    @Test
    fun `without an address there is nothing to log in to`() {
        val source = fx.source(configured = false)
        val doLogin = Kavita::class.java.getDeclaredMethod("doLogin").apply { isAccessible = true }

        val e = runCatching { doLogin.invoke(source) }.exceptionOrNull() as InvocationTargetException

        assertEquals(source.intl["pref_opds_must_setup_address"], e.targetException.message)
    }

    @Test
    fun `a bad stored address is rejected before any request`() {
        val source = fx.source()
        fx.prefs().edit().putString("Address", "nonsense").commit()
        val before = authAttempts()

        val e = popular(source)

        assertTrue(e is IOException)
        assertEquals(before, authAttempts())
    }

    @Test
    fun `the key is taken from the stored address when it is not stored separately`() {
        seriesRoute()
        fx.metadata()
        val source = fx.source()
        fx.awaitMetadata()
        fx.prefs().edit().remove("APIKEY").commit()

        val thumb = runBlocking { source.getPopularManga(1) }.mangas.single().thumbnail_url

        assertTrue(thumb, thumb!!.endsWith("apiKey=${fx.apiKey}"))
    }

    @Test
    fun `without any usable key the thumbnails carry an empty one`() {
        seriesRoute()
        val source = fx.source()

        fun thumb() = runBlocking { source.getPopularManga(1) }.mangas.single().thumbnail_url!!
        assertTrue(thumb().endsWith("apiKey=${fx.apiKey}"))

        fx.prefs().edit().putString("Address", "nonsense").remove("APIKEY").commit()
        assertTrue(thumb().endsWith("apiKey="))
        fx.prefs().edit().remove("Address").commit()
        assertTrue(thumb().endsWith("apiKey="))
    }

    // --- settings changed while a login is running ------------------------------------------

    @Test
    fun `a login that finishes after the settings changed is discarded`() {
        val started = CountDownLatch(1)
        val release = CountDownLatch(1)
        var calls = 0
        fx.route("POST", "/api/Plugin/authenticate") {
            if (calls++ == 0) {
                started.countDown()
                release.await(10, TimeUnit.SECONDS)
            }
            jsonResponse("""{"username":"u","token":"jwt-$calls"}""")
        }
        seriesRoute()
        val source = fx.source()
        assertTrue(started.await(10, TimeUnit.SECONDS))
        val second = thread { runCatching { popular(source) } }
        Thread.sleep(300)
        val pref = androidx.preference.PreferenceScreen().also { source.setupPreferenceScreen(it) }.preferences.first { it.key == "Address" }

        pref.userChanges("${fx.base}/api/opds/other-key")
        release.countDown()
        second.join(10_000)

        waitFor { authAttempts() >= 2 }
        assertNull(popular(source))
    }

    // --- metadata loading -------------------------------------------------------------------

    @Test
    fun `a failed login stops the metadata load`() {
        fx.route("POST", "/api/Plugin/authenticate") { jsonResponse("no", 401) }
        fx.metadata()
        val source = fx.source()

        waitFor { authAttempts() >= 1 }
        Thread.sleep(200)

        assertTrue(fx.requestsTo("/api/Metadata/genres").isEmpty())
        assertTrue(source.getFilterList().isNotEmpty())
    }

    @Test
    fun `a failing endpoint and a failing server info are survived`() {
        fx.metadata()
        fx.json("GET", "/api/Metadata/genres", "{}", code = 500)
        fx.json("GET", "/api/Server/server-info-slim", "{}", code = 500)
        val source = fx.source()

        waitFor { fx.requestsTo("/api/Server/server-info-slim").isNotEmpty() }

        assertEquals(1, fx.requestsTo("/api/Metadata/genres").size)
        assertNotNull(source.getFilterList())
    }

    @Test
    fun `no address means no metadata and no requests`() {
        val source = fx.source(configured = false)

        Thread.sleep(100)

        assertTrue(fx.requests.isEmpty())
        assertTrue(source.getFilterList().isNotEmpty())
    }

    @Test
    fun `metadata is not reloaded while it is fresh and cleanup forgets it`() {
        fx.metadata(genres = """[{"id":1,"title":"Action"}]""")
        val source = fx.source()
        fx.awaitMetadata()

        source.cleanup()

        assertTrue(source.getFilterList().none { it.name == "Genres" && (it as? eu.kanade.tachiyomi.source.model.Filter.Group<*>)?.state?.isNotEmpty() == true })
    }

    @Test
    fun `expired cache entries are dropped and the statistics count them`() {
        fx.metadata()
        val source = fx.source()
        fx.awaitMetadata()
        val cache = field(source, "metadataCache") as MutableMap<String, Any>
        val entry = Class.forName("eu.kanade.tachiyomi.extension.all.kavita.Kavita\$CacheEntry")
        val old = entry.declaredConstructors.first { it.parameterTypes.size == 2 }.apply { isAccessible = true }.newInstance("x", 0L)
        cache["old"] = old
        val stats = Kavita::class.java.getDeclaredMethod("getCacheStats").apply { isAccessible = true }

        assertTrue((stats.invoke(source) as String).contains("1 expired"))
        Kavita::class.java.getDeclaredMethod("cleanupExpiredCache").apply { isAccessible = true }.invoke(source)

        assertFalse(cache.containsKey("old"))
    }

    private fun field(
        target: Any,
        name: String,
    ): Any? = target.javaClass.getDeclaredField(name).apply { isAccessible = true }.get(target)

    // --- custom headers ---------------------------------------------------------------------

    private fun cookieClient(cookie: Boolean) {
        eu.kanade.tachiyomi.network.TestNetwork.client =
            OkHttpClient
                .Builder()
                .cookieJar(
                    object : CookieJar {
                        override fun saveFromResponse(
                            url: HttpUrl,
                            cookies: List<Cookie>,
                        ) {}

                        override fun loadForRequest(url: HttpUrl): List<Cookie> = if (cookie) listOf(Cookie.Builder().name("jar").value("1").domain(url.host).build()) else emptyList()
                    },
                ).build()
    }

    private fun lastHeaders(path: String) = fx.requestsTo(path).last().headers

    private fun seriesRoute() = fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1, "One")) }

    @Test
    fun `proxy headers are added to requests for the server`() {
        seriesRoute()
        fx.prefs().edit().putString(KavitaConstants.customHeadersPref, "# note\nX-Proxy: yes\n\nCF-Access: token").commit()
        val source = fx.source()

        runBlocking { source.getPopularManga(1) }

        assertEquals("yes", lastHeaders("/api/series/all-v2")["X-Proxy"])
        assertEquals("token", lastHeaders("/api/series/all-v2")["CF-Access"])
    }

    @Test
    fun `a proxy cookie joins the cookie of the jar`() {
        cookieClient(cookie = true)
        seriesRoute()
        fx.prefs().edit().putString(KavitaConstants.customHeadersPref, "Cookie: proxy=1").commit()
        val source = fx.source()

        runBlocking { source.getPopularManga(1) }

        assertEquals("jar=1; proxy=1", lastHeaders("/api/series/all-v2")["Cookie"])
    }

    @Test
    fun `a proxy cookie stands alone when the jar has none`() {
        cookieClient(cookie = false)
        seriesRoute()
        fx.prefs().edit().putString(KavitaConstants.customHeadersPref, "Cookie: proxy=1").commit()
        val source = fx.source()

        runBlocking { source.getPopularManga(1) }

        assertEquals("proxy=1", lastHeaders("/api/series/all-v2")["Cookie"])
    }

    @Test
    fun `invalid proxy headers are ignored entirely`() {
        seriesRoute()
        fx.prefs().edit().putString(KavitaConstants.customHeadersPref, "X-Proxy: yes\nAuthorization: x").commit()
        val source = fx.source()

        runBlocking { source.getPopularManga(1) }

        assertNull(lastHeaders("/api/series/all-v2")["X-Proxy"])
    }

    @Test
    fun `no proxy headers means nothing extra`() {
        seriesRoute()
        val source = fx.source()

        runBlocking { source.getPopularManga(1) }

        assertNull(lastHeaders("/api/series/all-v2")["X-Proxy"])
    }

    @Test
    fun `other servers never get the proxy headers or the token`() {
        fx.json("GET", "/other", "{}")
        fx.prefs().edit().putString(KavitaConstants.customHeadersPref, "X-Proxy: yes").commit()
        val source = fx.source()
        val elsewhere = "http://127.0.0.1:${fx.server.port}/other"

        source.client.newCall(GET(elsewhere)).execute().close()

        assertNull(lastHeaders("/other")["X-Proxy"])
        assertNull(lastHeaders("/other")["Authorization"])
    }

    // --- small things -----------------------------------------------------------------------

    @Test
    fun `the factory makes three sources`() {
        val sources = KavitaFactory().createSources()

        assertEquals(3, sources.size)
        assertEquals(3, sources.map { it.id }.toSet().size)
        sources.forEach { (it as Kavita).cleanup() }
    }

    @Test
    fun `exceptions can wrap a cause`() {
        val cause = RuntimeException("x")

        assertEquals(cause, Kavita.LoginErrorException(cause).cause)
        assertEquals(cause, Kavita.EmptyRequestBody(cause).cause)
        assertEquals(cause, Kavita.LoadingFilterFailed(cause).cause)
        assertEquals("m", Kavita.LoginErrorException("m").message)
        assertEquals("m", Kavita.EmptyRequestBody("m").message)
        assertEquals("m", Kavita.LoadingFilterFailed("m").message)
    }
}
