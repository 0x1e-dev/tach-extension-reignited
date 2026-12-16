package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.dto.SeriesDto
import kotlinx.serialization.encodeToString
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest

fun series(
    id: Int,
    name: String = "Series $id",
    library: String? = "Manga",
    libraryId: Int = 1,
    format: Int = 1,
) = SeriesDto(
    id = id,
    name = name,
    pages = 10,
    pagesRead = 0,
    userRating = 0f,
    format = format,
    libraryId = libraryId,
    libraryName = library,
)

const val ONE_PAGE = """{"currentPage":1,"itemsPerPage":20,"totalItems":1,"totalPages":1}"""
const val TWO_PAGES = """{"currentPage":1,"itemsPerPage":20,"totalItems":40,"totalPages":2}"""

fun seriesResponse(
    vararg items: SeriesDto,
    pagination: String = ONE_PAGE,
): MockResponse = jsonResponse(testJson.encodeToString(items.toList())).addHeader("Pagination", pagination)

fun RecordedRequest.bodyText(): String = body.clone().readUtf8()

/** Polls [cond] for up to [timeoutMs]; the extension loads metadata on a background scope. */
fun waitFor(
    timeoutMs: Long = 5000,
    cond: () -> Boolean,
) {
    val end = System.currentTimeMillis() + timeoutMs
    while (!cond()) {
        check(System.currentTimeMillis() < end) { "condition not met in ${timeoutMs}ms" }
        Thread.sleep(10)
    }
}

/** Routes for every metadata endpoint the extension loads at start-up. */
fun Fixture.metadata(
    genres: String = "[]",
    tags: String = "[]",
    ageRatings: String = "[]",
    collections: String = "[]",
    languages: String = "[]",
    libraries: String = "[]",
    people: String = "[]",
    pubStatus: String = "[]",
    smartFilters: String = "[]",
) {
    json("GET", "/api/Metadata/genres", genres)
    json("GET", "/api/Metadata/tags", tags)
    json("GET", "/api/Metadata/age-ratings", ageRatings)
    json("GET", "/api/Collection", collections)
    json("GET", "/api/Metadata/languages", languages)
    json("GET", "/api/Library/libraries", libraries)
    json("GET", "/api/Metadata/people", people)
    json("GET", "/api/Metadata/publication-status", pubStatus)
    json("GET", "/api/filter", smartFilters)
    json("GET", "/api/Server/server-info-slim", """{"installId":"i","isDocker":false,"kavitaVersion":"0.8.0"}""")
}

/** Waits until the background metadata load of [source] has finished. */
fun Fixture.awaitMetadata() = waitFor { requestsTo("/api/Server/server-info-slim").isNotEmpty() }
