package eu.kanade.tachiyomi.extension.all.kavita

import android.app.Application
import android.content.SharedPreferences
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.TestNetwork
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/** In-memory SharedPreferences. Applies at once, like commit(). */
class FakePrefs : SharedPreferences {
    val data = ConcurrentHashMap<String, Any>()

    /** Makes clear() throw, like a store that cannot be written. */
    @Volatile
    var failOnClear = false

    override fun getAll(): MutableMap<String, *> = data.toMutableMap()

    override fun getString(
        key: String?,
        defValue: String?,
    ): String? = data[key] as String? ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(
        key: String?,
        defValues: MutableSet<String>?,
    ): MutableSet<String>? = (data[key] as Set<String>?)?.toMutableSet() ?: defValues

    override fun getInt(
        key: String?,
        defValue: Int,
    ): Int = data[key] as Int? ?: defValue

    override fun getLong(
        key: String?,
        defValue: Long,
    ): Long = data[key] as Long? ?: defValue

    override fun getFloat(
        key: String?,
        defValue: Float,
    ): Float = data[key] as Float? ?: defValue

    override fun getBoolean(
        key: String?,
        defValue: Boolean,
    ): Boolean = data[key] as Boolean? ?: defValue

    override fun contains(key: String?): Boolean = data.containsKey(key)

    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) {}

    override fun edit(): SharedPreferences.Editor =
        object : SharedPreferences.Editor {
            private val puts = mutableMapOf<String, Any?>()
            private var clear = false

            private fun put(
                k: String?,
                v: Any?,
            ) = apply { puts[k!!] = v }

            override fun putString(
                key: String?,
                value: String?,
            ) = put(key, value)

            override fun putStringSet(
                key: String?,
                values: MutableSet<String>?,
            ) = put(key, values)

            override fun putInt(
                key: String?,
                value: Int,
            ) = put(key, value)

            override fun putLong(
                key: String?,
                value: Long,
            ) = put(key, value)

            override fun putFloat(
                key: String?,
                value: Float,
            ) = put(key, value)

            override fun putBoolean(
                key: String?,
                value: Boolean,
            ) = put(key, value)

            override fun remove(key: String?) = apply { puts[key!!] = null }

            override fun clear() =
                apply {
                    check(!failOnClear) { "store is read-only" }
                    clear = true
                }

            override fun commit(): Boolean {
                if (clear) data.clear()
                puts.forEach { (k, v) -> if (v == null) data.remove(k) else data[k] = v }
                return true
            }

            override fun apply() {
                commit()
            }
        }
}

class FakeApp : Application() {
    val stores = ConcurrentHashMap<String, FakePrefs>()

    override fun getSharedPreferences(
        name: String?,
        mode: Int,
    ): SharedPreferences = stores.getOrPut(name!!) { FakePrefs() }
}

val testJson =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
    }

/** What the extension computes as a source id for suffix [suffix], with version id 1. */
fun prefsNameFor(suffix: String): String {
    val bytes = MessageDigest.getInstance("MD5").digest("kavita_$suffix/all/1".toByteArray())
    val id = (0..7).map { bytes[it].toLong() and 0xff shl 8 * (7 - it) }.reduce(Long::or) and Long.MAX_VALUE
    return "source_$id"
}

/**
 * Injekt keeps the first instance registered for a type, so the app is registered once for the
 * whole test run and each [Fixture] only resets what it holds.
 */
val sharedApp: FakeApp =
    FakeApp().also {
        Injekt.addSingleton<Application>(it)
        Injekt.addSingleton(NetworkHelper(it))
        Injekt.addSingleton<Json>(testJson)
    }

typealias Route = (RecordedRequest) -> MockResponse

fun jsonResponse(
    body: String,
    code: Int = 200,
): MockResponse =
    MockResponse()
        .setResponseCode(code)
        .addHeader("Content-Type", "application/json")
        .setBody(body)

/**
 * A fake Kavita server on localhost plus everything the extension finds in the host app:
 * preferences, Injekt registrations and a client that talks to the fake.
 */
class Fixture : AutoCloseable {
    val apiKey = "test-api-key"
    val routes = ConcurrentHashMap<String, Route>()
    val requests = CopyOnWriteArrayList<RecordedRequest>()
    val app: FakeApp = sharedApp
    val sources = mutableListOf<Kavita>()

    val server =
        MockWebServer().apply {
            dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        requests += request
                        val key = "${request.method} ${request.requestUrl!!.encodedPath}"
                        return routes[key]?.invoke(request) ?: MockResponse().setResponseCode(404)
                    }
                }
            start()
        }

    /** http://localhost:port, no trailing slash. */
    val base: String get() = server.url("/").toString().trimEnd('/')
    val address: String get() = "$base/api/opds/$apiKey"

    init {
        TestNetwork.client =
            OkHttpClient
                .Builder()
                .connectTimeout(5, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .build()
        app.stores.clear()
        route("POST", "/api/Plugin/authenticate") { jsonResponse("""{"username":"u","token":"jwt-1"}""") }
    }

    fun route(
        method: String,
        path: String,
        handler: Route,
    ) {
        routes["$method $path"] = handler
    }

    fun json(
        method: String,
        path: String,
        body: String,
        code: Int = 200,
    ) = route(method, path) { jsonResponse(body, code) }

    fun prefs(suffix: String = "1"): FakePrefs = app.getSharedPreferences(prefsNameFor(suffix), 0) as FakePrefs

    /** Fills the preferences the way a saved OPDS address does. */
    fun configure(suffix: String = "1") {
        prefs(suffix).edit()
            .putString("Address", address)
            .putString("BASEURL", base)
            .putString("APIURL", "$base/api")
            .putString("APIKEY", apiKey)
            .commit()
    }

    fun source(
        suffix: String = "1",
        configured: Boolean = true,
    ): Kavita {
        if (configured) configure(suffix)
        return Kavita(suffix).also { sources += it }
    }

    fun requestsTo(path: String): List<RecordedRequest> = requests.filter { it.requestUrl!!.encodedPath == path }

    override fun close() {
        sources.forEach { it.cleanup() }
        server.shutdown()
    }
}
