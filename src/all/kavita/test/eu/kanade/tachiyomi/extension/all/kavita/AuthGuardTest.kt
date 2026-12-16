package eu.kanade.tachiyomi.extension.all.kavita

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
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
