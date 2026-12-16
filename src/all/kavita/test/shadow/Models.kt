@file:Suppress("ktlint:standard:filename", "unused")

package eu.kanade.tachiyomi.source.model

import android.net.Uri
import kotlinx.serialization.json.JsonObject

// Test stand-ins for the extension library classes. On the JVM the library jar only holds
// `Stub!` bodies, so these are the real behaviour as far as the extension relies on it.

enum class UpdateStrategy { ALWAYS_UPDATE, ONLY_FETCH_ONCE }

interface SManga {
    var url: String
    var title: String
    var altTitles: List<String>
    var artist: String?
    var author: String?
    var language: String?
    var contentRating: ContentRating?
    var rating: Rating?
    var description: String?
    var genres: List<String>
    var externalLinks: List<ExternalLink>
    var extraInfo: List<ExtraInfo>
    var trackers: Map<Tracker, String>
    var readingMode: ReadingMode?
    var status: Int
    var thumbnail_url: String?
    var update_strategy: UpdateStrategy
    var initialized: Boolean
    var memo: JsonObject

    /** The comma separated form of [genres], as the library keeps it for older callers. */
    var genre: String?
        get() = genres.takeIf { it.isNotEmpty() }?.joinToString(", ")
        set(value) {
            genres = value?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        }

    enum class ContentRating { Everyone, Teen, Mature, Adults }

    enum class ReadingMode { RightToLeft, LeftToRight, LongStrip }

    enum class Tracker {
        AniList,
        Bangumi,
        Comick,
        Hikka,
        Kitsu,
        MangaBaka,
        MangaUpdates,
        MyAnimeList,
        Shikimori,
        AnimePlanet,
        NovelUpdates,
    }

    data class Rating(
        val score: Int,
        val votes: Int? = null,
    )

    data class ExternalLink(
        val label: String,
        val url: String,
        val language: String? = null,
    )

    data class ExtraInfo(
        val label: String,
        val value: String,
    )

    companion object {
        const val UNKNOWN = 0
        const val ONGOING = 1
        const val COMPLETED = 2
        const val LICENSED = 3
        const val PUBLISHING_FINISHED = 4
        const val CANCELLED = 5
        const val ON_HIATUS = 6

        fun create(): SManga = SMangaImpl()
    }
}

class SMangaImpl : SManga {
    override var url: String = ""
    override var title: String = ""
    override var altTitles: List<String> = emptyList()
    override var artist: String? = null
    override var author: String? = null
    override var language: String? = null
    override var contentRating: SManga.ContentRating? = null
    override var rating: SManga.Rating? = null
    override var description: String? = null
    override var genres: List<String> = emptyList()
    override var externalLinks: List<SManga.ExternalLink> = emptyList()
    override var extraInfo: List<SManga.ExtraInfo> = emptyList()
    override var trackers: Map<SManga.Tracker, String> = emptyMap()
    override var readingMode: SManga.ReadingMode? = null
    override var status: Int = 0
    override var thumbnail_url: String? = null
    override var update_strategy: UpdateStrategy = UpdateStrategy.ALWAYS_UPDATE
    override var initialized: Boolean = false
    override var memo: JsonObject = JsonObject(emptyMap())
}

interface SChapter {
    var url: String
    var name: String
    var thumbnail: Thumbnail?
    var volume: String?
    var number: String?
    var scanlators: List<String>
    var date_upload: Long
    var memo: JsonObject

    /** [number] as a float, -1 when the chapter has none. */
    var chapter_number: Float
        get() = number?.toFloatOrNull() ?: -1f
        set(value) {
            number = value.takeIf { it >= 0 }?.toString()
        }

    var scanlator: String?
        get() = scanlators.takeIf { it.isNotEmpty() }?.joinToString(", ")
        set(value) {
            scanlators = value?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        }

    data class Thumbnail(
        val url: String,
        val aspectRatio: Double,
    )

    companion object {
        fun create(): SChapter = SChapterImpl()
    }
}

class SChapterImpl : SChapter {
    override var url: String = ""
    override var name: String = ""
    override var thumbnail: SChapter.Thumbnail? = null
    override var volume: String? = null
    override var number: String? = null
    override var scanlators: List<String> = emptyList()
    override var date_upload: Long = 0
    override var memo: JsonObject = JsonObject(emptyMap())
}

class Page(
    val url: String = "",
    var imageUrl: String? = null,
    var musicKey: String? = null,
) {
    // The app sets the index; a source builds pages without it.
    var index: Int = 0
    var uri: Uri? = null

    constructor(index: Int, url: String = "", imageUrl: String? = null, uri: Uri? = null) : this(url, imageUrl) {
        this.index = index
        this.uri = uri
    }
}

data class MangasPage(
    val mangas: List<SManga>,
    val hasNextPage: Boolean,
)

class SMangaUpdate(
    val manga: suspend () -> SManga,
    val chapters: suspend () -> List<SChapter>,
    val related: suspend () -> List<SManga> = { emptyList() },
)

class FilterList(
    val list: List<Filter<*>>,
) : List<Filter<*>> by list {
    constructor(vararg fs: Filter<*>) : this(if (fs.isEmpty()) emptyList() else fs.asList())
}

sealed class Filter<T>(
    val name: String,
    var state: T,
) {
    open class Header(
        name: String,
    ) : Filter<Any>(name, 0)

    open class Separator(
        name: String = "",
    ) : Filter<Any>(name, 0)

    abstract class Select<V>(
        name: String,
        val values: Array<V>,
        state: Int = 0,
    ) : Filter<Int>(name, state)

    abstract class Text(
        name: String,
        state: String = "",
    ) : Filter<String>(name, state)

    abstract class CheckBox(
        name: String,
        state: Boolean = false,
    ) : Filter<Boolean>(name, state)

    abstract class TriState(
        name: String,
        state: Int = STATE_IGNORE,
    ) : Filter<Int>(name, state) {
        fun isIgnored() = state == STATE_IGNORE

        fun isIncluded() = state == STATE_INCLUDE

        fun isExcluded() = state == STATE_EXCLUDE

        companion object {
            const val STATE_IGNORE = 0
            const val STATE_INCLUDE = 1
            const val STATE_EXCLUDE = 2
        }
    }

    abstract class Group<V>(
        name: String,
        state: List<V>,
    ) : Filter<List<V>>(name, state)

    abstract class Sort(
        name: String,
        val values: Array<String>,
        state: Selection? = null,
    ) : Filter<Sort.Selection?>(name, state) {
        data class Selection(
            val index: Int,
            val ascending: Boolean,
        )
    }
}
