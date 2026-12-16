@file:Suppress("ktlint:standard:filename", "unused")

package eu.kanade.tachiyomi.network

import android.content.Context
import okhttp3.OkHttpClient

class NetworkHelper(
    @Suppress("UNUSED_PARAMETER") context: Context,
) {
    val client: OkHttpClient get() = TestNetwork.client
    val cloudflareClient: OkHttpClient get() = TestNetwork.client
}

/** The client every source built in a test gets, with sockets only to the local fake server. */
object TestNetwork {
    @Volatile
    var client: OkHttpClient = OkHttpClient()
}
