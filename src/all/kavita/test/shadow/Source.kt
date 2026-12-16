@file:Suppress("ktlint:standard:filename", "unused", "MemberVisibilityCanBePrivate")

package eu.kanade.tachiyomi.source.online

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** The part of the library's HttpSource the extension builds on. Hooks it never uses throw. */
abstract class HttpSource : CatalogueSource {
    protected val network: NetworkHelper get() = Injekt.get()

    abstract val baseUrl: String

    open val homeUrl: String get() = baseUrl

    open val versionId: Int get() = 1

    override val id: Long get() = 0L

    val headers: Headers by lazy { headersBuilder().build() }

    open val client: OkHttpClient get() = network.client

    protected open fun headersBuilder(): Headers.Builder = Headers.Builder().add("User-Agent", "test")

    protected open fun popularMangaRequest(page: Int): Request = throw UnsupportedOperationException()

    protected open fun popularMangaParse(response: Response): MangasPage = throw UnsupportedOperationException()

    protected open fun searchMangaRequest(
        page: Int,
        query: String,
        filters: FilterList,
    ): Request = throw UnsupportedOperationException()

    protected open fun searchMangaParse(response: Response): MangasPage = throw UnsupportedOperationException()

    protected open fun latestUpdatesRequest(page: Int): Request = throw UnsupportedOperationException()

    protected open fun latestUpdatesParse(response: Response): MangasPage = throw UnsupportedOperationException()

    open fun mangaDetailsRequest(manga: SManga): Request = GET(baseUrl + manga.url, headers)

    protected open fun mangaDetailsParse(response: Response): SManga = throw UnsupportedOperationException()

    protected open fun chapterListRequest(manga: SManga): Request = GET(baseUrl + manga.url, headers)

    protected open fun chapterListParse(response: Response): List<SChapter> = throw UnsupportedOperationException()

    protected open fun pageListRequest(chapter: SChapter): Request = GET(baseUrl + chapter.url, headers)

    protected open fun pageListParse(response: Response): List<Page> = throw UnsupportedOperationException()

    protected open fun imageUrlRequest(page: Page): Request = GET(page.url, headers)

    protected open fun imageUrlParse(response: Response): String = throw UnsupportedOperationException()

    protected open fun imageRequest(page: Page): Request = GET(page.imageUrl!!, headers)

    open suspend fun getImageUrl(page: Page): String = throw UnsupportedOperationException()

    fun SChapter.setUrlWithoutDomain(orig: String) {
        url = orig.removePrefix(baseUrl)
    }

    fun SManga.setUrlWithoutDomain(orig: String) {
        url = orig.removePrefix(baseUrl)
    }

    open fun getMangaUrl(manga: SManga): String = baseUrl + manga.url

    open fun getChapterUrl(chapter: SChapter): String = baseUrl + chapter.url

    open fun prepareNewChapter(
        chapter: SChapter,
        manga: SManga,
    ) {}

    override suspend fun getPopularManga(page: Int): MangasPage = throw UnsupportedOperationException()

    override suspend fun getLatestUpdates(page: Int): MangasPage = throw UnsupportedOperationException()

    override suspend fun getSearchManga(
        page: Int,
        query: String,
        filterList: FilterList,
    ): MangasPage = throw UnsupportedOperationException()

    override suspend fun getMangaUpdate(
        manga: SManga,
        chapters: List<SChapter>,
        fetchDetails: Boolean,
        fetchChapters: Boolean,
    ): SMangaUpdate = throw UnsupportedOperationException()

    override suspend fun getPageList(chapter: SChapter): List<Page> = throw UnsupportedOperationException()

    override fun getFilterList(): FilterList = FilterList()
}
