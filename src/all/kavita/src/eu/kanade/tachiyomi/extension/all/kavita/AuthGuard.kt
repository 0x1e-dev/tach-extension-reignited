package eu.kanade.tachiyomi.extension.all.kavita

import okhttp3.HttpUrl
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
