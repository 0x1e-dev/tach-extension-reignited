package eu.kanade.tachiyomi.extension.all.kavita

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import kotlin.coroutines.cancellation.CancellationException

class AuthGuardTest {
    private val serverA = "https://a.example:5000/api".toHttpUrl()

    @Test
    fun `token is kept for the server that issued it`() {
        assertEquals("t", tokenFor("https://a.example:5000/api/Series/1".toHttpUrl(), "t", serverA))
    }

    @Test
    fun `token is withheld from another server`() {
        assertNull(tokenFor("https://b.example:5000/api/Series/1".toHttpUrl(), "t", serverA))
    }

    @Test
    fun `token is withheld on a changed port or scheme`() {
        assertNull(tokenFor("https://a.example:5001/api/Series/1".toHttpUrl(), "t", serverA))
        assertNull(tokenFor("http://a.example:5000/api/Series/1".toHttpUrl(), "t", serverA))
    }

    @Test
    fun `no token and no issuing server give nothing`() {
        val url = "https://a.example:5000/api/Series/1".toHttpUrl()
        assertNull(tokenFor(url, "", serverA))
        assertNull(tokenFor(url, "t", null))
    }

    @Test
    fun `runCatchingKeepCancel captures failures but not cancellation`() {
        assertTrue(runCatchingKeepCancel { error("boom") }.isFailure)
        assertEquals(1, runCatchingKeepCancel { 1 }.getOrNull())
        try {
            runCatchingKeepCancel { throw CancellationException("cancelled") }
            fail("cancellation must propagate")
        } catch (_: CancellationException) {
        }
    }
}

class AuthInterceptorTest {
    private val api = "https://a.example:5000/api".toHttpUrl()
    private val other = "https://b.example:5000/api".toHttpUrl()

    private val events = mutableListOf<String>()
    private val sent = mutableListOf<Request>()
    private var token = "tok"
    private var issuedFor: HttpUrl? = api
    private var configured: HttpUrl? = api
    private var loginFailure: Exception? = null
    private val codes = ArrayDeque<Int>()

    private fun client(): OkHttpClient =
        OkHttpClient
            .Builder()
            .addInterceptor(
                AuthInterceptor(
                    serverUrl = { configured },
                    session = {
                        events += "session"
                        token to issuedFor
                    },
                    login = {
                        events += "login"
                        loginFailure?.let { throw it }
                    },
                    noTokenMessage = { "no token" },
                    settingsChangedMessage = { "settings changed" },
                    expire = { stale ->
                        events += "expire $stale"
                        token = "fresh"
                    },
                ),
            ).addInterceptor { chain ->
                // Stands in for the network: records what would have been sent.
                sent += chain.request()
                Response
                    .Builder()
                    .request(chain.request())
                    .protocol(Protocol.HTTP_1_1)
                    .code(codes.removeFirstOrNull() ?: 200)
                    .message("m")
                    .build()
            }.build()

    private fun call(
        url: HttpUrl,
        noAuth: Boolean = false,
        header: String? = null,
    ) {
        val builder = Request.Builder().url(url)
        if (noAuth) builder.tag(NoAuth::class.java, NoAuth)
        if (header != null) builder.header("Authorization", header)
        client().newCall(builder.build()).execute().close()
    }

    private fun failure(block: () -> Unit): IOException {
        try {
            block()
        } catch (e: IOException) {
            return e
        }
        fail("expected IOException")
        throw AssertionError()
    }

    @Test
    fun `logs in first, then adds the token for the configured server`() {
        call("https://a.example:5000/api/Series/1".toHttpUrl())

        assertEquals(listOf("login", "session"), events)
        assertEquals("Bearer tok", sent.single().header("Authorization"))
    }

    @Test
    fun `a refused token is expired, the login repeated and the request sent again`() {
        codes += 401

        call("https://a.example:5000/api/Series/1".toHttpUrl())

        assertEquals(listOf("login", "session", "expire tok", "login", "session"), events)
        assertEquals(listOf("Bearer tok", "Bearer fresh"), sent.map { it.header("Authorization") })
    }

    @Test
    fun `a second refusal is handed to the caller instead of looping`() {
        codes += listOf(401, 401)

        call("https://a.example:5000/api/Series/1".toHttpUrl())

        assertEquals(2, sent.size)
    }

    @Test
    fun `replaces a stale token with the current one`() {
        call("https://a.example:5000/api/Series/1".toHttpUrl(), header = "Bearer old")

        assertEquals("Bearer tok", sent.single().header("Authorization"))
    }

    @Test
    fun `the login request is passed through without login or token`() {
        call("https://a.example:5000/api/Plugin/authenticate".toHttpUrl(), noAuth = true)

        assertTrue(events.isEmpty())
        assertNull(sent.single().header("Authorization"))
    }

    @Test
    fun `a request for another server gets no login and no token`() {
        call("https://b.example:5000/api/Series/1".toHttpUrl())

        assertTrue(events.isEmpty())
        assertNull(sent.single().header("Authorization"))
    }

    @Test
    fun `nothing is configured, so nothing is added`() {
        configured = null

        call("https://a.example:5000/api/Series/1".toHttpUrl())

        assertTrue(events.isEmpty())
        assertNull(sent.single().header("Authorization"))
    }

    @Test
    fun `an IOException from login is rethrown as it is`() {
        val boom = IOException("offline")
        loginFailure = boom

        val e = failure { call("https://a.example:5000/api/Series/1".toHttpUrl()) }

        assertSame(boom, e)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `other login failures become an IOException with the same message`() {
        val boom = IllegalStateException("bad credentials")
        loginFailure = boom

        val e = failure { call("https://a.example:5000/api/Series/1".toHttpUrl()) }

        assertEquals("bad credentials", e.message)
        assertSame(boom, e.cause)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `an empty token after login fails the request`() {
        token = ""

        val e = failure { call("https://a.example:5000/api/Series/1".toHttpUrl()) }

        assertEquals("no token", e.message)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `a token issued for another server is never sent`() {
        issuedFor = other

        val e = failure { call("https://a.example:5000/api/Series/1".toHttpUrl()) }

        assertEquals("settings changed", e.message)
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `a token with no known issuer is never sent`() {
        issuedFor = null

        val e = failure { call("https://a.example:5000/api/Series/1".toHttpUrl()) }

        assertEquals("settings changed", e.message)
        assertTrue(sent.isEmpty())
    }
}

class ReadServerTest {
    @Test
    fun `reads both values`() {
        val s = readServer(Any(), { "https://a/api" }, { "key" })

        assertEquals("https://a/api", s.apiUrl)
        assertEquals("key", s.apiKey)
    }

    @Test
    fun `reads under the lock the settings writer holds`() {
        val lock = Any()
        val held = mutableListOf<Boolean>()

        readServer(
            lock,
            {
                held += Thread.holdsLock(lock)
                "u"
            },
            {
                held += Thread.holdsLock(lock)
                "k"
            },
        )

        assertEquals(listOf(true, true), held)
    }

    @Test
    fun `a concurrent settings change never yields a mixed pair`() {
        val lock = Any()
        var url = "a"
        var key = "a"
        val running = AtomicBoolean(true)
        val writer =
            thread {
                var n = 0
                while (running.get()) {
                    val v = if (n++ % 2 == 0) "a" else "b"
                    synchronized(lock) {
                        url = v
                        key = v
                    }
                }
            }
        try {
            repeat(20_000) {
                val s = readServer(lock, { url }, { key })
                assertEquals(s.apiUrl, s.apiKey)
            }
        } finally {
            running.set(false)
            writer.join()
        }
    }
}
