package eu.kanade.tachiyomi.extension.all.kavita

import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** Compares scheme, host and effective port, so a downgrade or port change is not trusted. */
internal fun HttpUrl.isSameOriginAs(other: HttpUrl?): Boolean =
    other != null &&
        scheme.equals(other.scheme, ignoreCase = true) &&
        host.equals(other.host, ignoreCase = true) &&
        port == other.port

/**
 * The login token a request to [url] may carry: the current [token], and only while the server
 * that issued it ([issuedFor]) is the one being called. Null means the settings changed after
 * the request was built, so it must not go out with that token.
 */
internal fun tokenFor(
    url: HttpUrl,
    token: String,
    issuedFor: HttpUrl?,
): String? = token.takeIf { it.isNotEmpty() && url.isSameOriginAs(issuedFor) }

/** [runCatching] that lets coroutine cancellation through instead of swallowing it. */
internal inline fun <T> runCatchingKeepCancel(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

/** Marks a request that must go out without a token (the login request itself). */
internal object NoAuth

/**
 * Adds the login token to requests for the configured server, logging in first when there is
 * none. Interceptors run on an OkHttp thread, so the blocking [login] never ties up the caller's
 * coroutine. The token is only added if the server being called is the one that issued it. A
 * request built for a server the settings no longer point at goes out without a token, so
 * another server's token is never sent. A 401 means the server no longer accepts that token
 * (it expired, or the server restarted and dropped its sessions): the token is expired, the
 * login repeated and the request sent once more.
 */
internal class AuthInterceptor(
    private val serverUrl: () -> HttpUrl?,
    private val session: () -> Pair<String, HttpUrl?>,
    private val login: () -> Unit,
    private val noTokenMessage: () -> String,
    private val settingsChangedMessage: () -> String,
    private val expire: (String) -> Unit,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.tag(NoAuth::class.java) != null || !request.url.isSameOriginAs(serverUrl())) {
            return chain.proceed(request)
        }
        val (response, sentToken) = send(chain, request)
        if (response.code != 401) return response
        response.close()
        expire(sentToken)
        return send(chain, request).first
    }

    private fun send(
        chain: Interceptor.Chain,
        request: Request,
    ): Pair<Response, String> {
        try {
            login()
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            // An interceptor must throw IOException, or OkHttp replaces the message with "canceled due to ...".
            throw IOException(e.message, e)
        }
        val (token, issuedFor) = session()
        if (token.isEmpty()) throw IOException(noTokenMessage())
        val current = tokenFor(request.url, token, issuedFor) ?: throw IOException(settingsChangedMessage())
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $current").build()) to current
    }
}

/** A server's API URL and API key, read together. */
internal class Server(
    val apiUrl: String,
    val apiKey: String,
)

/**
 * Reads URL and key under [lock]. The settings writer changes them under the same lock, so the
 * pair always comes from one save and never mixes two servers.
 */
internal fun readServer(
    lock: Any,
    apiUrl: () -> String,
    apiKey: () -> String,
): Server = synchronized(lock) { Server(apiUrl(), apiKey()) }
