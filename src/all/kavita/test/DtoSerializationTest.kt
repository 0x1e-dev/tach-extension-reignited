package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.dto.AuthenticationDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.AuthorDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterStatementDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterV2Dto
import eu.kanade.tachiyomi.extension.all.kavita.dto.LibraryDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataAgeRatings
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataCollections
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataGenres
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataLanguages
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataLibrary
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataPeople
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataPubStatus
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataTag
import eu.kanade.tachiyomi.extension.all.kavita.dto.MetadataUserRatings
import eu.kanade.tachiyomi.extension.all.kavita.dto.PaginationInfo
import eu.kanade.tachiyomi.extension.all.kavita.dto.PersonSearchDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.RatingDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.ReadingListDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.ReadingListItemDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.RecommendationsDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.RelatedSeriesItem
import eu.kanade.tachiyomi.extension.all.kavita.dto.RelatedSeriesResponse
import eu.kanade.tachiyomi.extension.all.kavita.dto.RelationDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.RelationName
import eu.kanade.tachiyomi.extension.all.kavita.dto.SeriesDetailPlusDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.SeriesDetailPlusWrapperDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.SeriesPlus
import eu.kanade.tachiyomi.extension.all.kavita.dto.ServerInfoDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.SmartFilter
import eu.kanade.tachiyomi.extension.all.kavita.dto.SortOptions
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Test

/** The models are only read from the server; writing them back proves nothing is lost or renamed. */
class DtoSerializationTest {
    private inline fun <reified T> roundTrip(value: T) {
        assertEquals(value, testJson.decodeFromString<T>(testJson.encodeToString(value)))
    }

    @Test
    fun `metadata models survive a round trip`() {
        roundTrip(MetadataGenres(1, "g"))
        roundTrip(MetadataPeople(1, "n", 2))
        roundTrip(MetadataPubStatus(1, "t"))
        roundTrip(MetadataTag(1, "t"))
        roundTrip(MetadataAgeRatings(1, "t"))
        roundTrip(MetadataUserRatings(1, "t"))
        roundTrip(MetadataLanguages("en", "English"))
        roundTrip(MetadataLibrary(1, "l", 0))
        roundTrip(MetadataCollections(1, "c"))
        roundTrip(SmartFilter(1, "n", "f"))
    }

    @Test
    fun `response models survive a round trip`() {
        roundTrip(AuthenticationDto("u", "t"))
        roundTrip(PaginationInfo(1, 2, 3, 4))
        roundTrip(ServerInfoDto("id", true, "0.8.7"))
        roundTrip(LibraryDto(1, "l", 0))
    }

    @Test
    fun `series models survive a round trip`() {
        val item = RelatedSeriesItem(1, "n", "c", 2, "lib", 1)
        roundTrip(series(1, "One"))
        roundTrip(SeriesDetailPlusDto(1, "lib", 2, "s", listOf(MetadataGenres(1, "g")), listOf(MetadataTag(2, "t")), listOf(MetadataPeople(3, "w")), listOf(MetadataPeople(4, "a")), 1, 2f, listOf(RatingDto())))
        roundTrip(SeriesPlus(1f, "s", listOf(RelationDto(RelationName("e", "r", "n", "p"), 1, 2, 3, 4, 5))))
        roundTrip(SeriesDetailPlusWrapperDto(SeriesPlus(), listOf(RatingDto(1f, 2, 3, 4, "u")), RecommendationsDto(listOf(series(1, "One")))))
        roundTrip(RelatedSeriesResponse(1, listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item), listOf(item)))
        roundTrip(AuthorDto("n", "r"))
    }

    @Test
    fun `volumes, chapters and reading lists survive a round trip`() {
        val chapter = chapterDto(files = listOf(fileDto(bytes = 5)))
        roundTrip(chapter)
        roundTrip(volumeDto(chapters = listOf(chapter)))
        roundTrip(fileDto(bytes = 5))
        val item = ReadingListItemDto(1, 0, 2, 3, "s", "1", "2", "t", 4, "ti", "su", "2020-01-01T00:00:00", "lib", 5)
        roundTrip(item)
        roundTrip(ReadingListDto(1, "t", "c", true, "s", 2, 2000, 1, 2001, 2, "o", listOf(item)))
    }

    @Test
    fun `filters survive a round trip`() {
        roundTrip(FilterV2Dto(1, "n", mutableListOf(FilterStatementDto(1, 2, "v")), 0, SortOptions(2, false), 10))
        roundTrip(PersonSearchDto(1, "n", 2))
    }
}
