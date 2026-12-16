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

fun fileDto(
    id: Int = 1,
    bytes: Long = 0,
    extension: String = "cbz",
) = eu.kanade.tachiyomi.extension.all.kavita.dto.FileDto(id = id, bytes = bytes, extension = extension)

fun chapterDto(
    id: Int = 1,
    number: String = "1",
    min: Double = number.toDoubleOrNull() ?: 0.0,
    max: Double = min,
    pages: Int = 5,
    range: String = number,
    title: String = "",
    titleName: String? = null,
    volumeId: Int = 1,
    files: List<eu.kanade.tachiyomi.extension.all.kavita.dto.FileDto>? = null,
    created: String = "2020-01-02T03:04:05",
    releaseDate: String = "",
    hasCover: Boolean? = null,
    pagesRead: Int = 0,
) = eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterDto(
    id = id,
    range = range,
    number = number,
    minNumber = min,
    maxNumber = max,
    pages = pages,
    isSpecial = false,
    title = title,
    titleName = titleName,
    pagesRead = pagesRead,
    coverImageLocked = false,
    hasCoverImage = hasCover,
    volumeId = volumeId,
    created = created,
    lastModifiedUtc = "2021-01-01T00:00:00",
    releaseDate = releaseDate,
    files = files,
)

fun volumeDto(
    id: Int = 1,
    min: Double = 1.0,
    max: Double = min,
    name: String = "",
    pages: Int = 5,
    chapters: List<eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterDto> = emptyList(),
    seriesId: Int = 7,
    hasCover: Boolean? = null,
    pagesRead: Int = 0,
) = eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto(
    id = id,
    minNumber = min,
    maxNumber = max,
    name = name,
    pages = pages,
    pagesRead = pagesRead,
    lastModified = "2022-02-02T00:00:00",
    created = "2020-01-02T03:04:05",
    seriesId = seriesId,
    hasCoverImage = hasCover,
    chapters = chapters,
)

const val UNNUMBERED_VOLUME = -100000.0
const val SPECIAL = 100000.0
