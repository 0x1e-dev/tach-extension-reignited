package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterComparison
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterField
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterStatementDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterV2Dto
import eu.kanade.tachiyomi.extension.all.kavita.dto.restrictToLibraries
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryRestrictionTest {
    private fun include(ids: String) = FilterStatementDto(FilterComparison.Contains.type, FilterField.Libraries.type, ids)

    private fun restricted(
        vararg statements: FilterStatementDto,
        allowed: List<Int> = listOf(1, 2),
    ) = FilterV2Dto(statements = statements.toMutableList()).apply { restrictToLibraries(allowed) }.statements.toList()

    @Test
    fun `adds the allowed libraries to the query`() {
        assertEquals(listOf(include("1,2")), restricted())
    }

    @Test
    fun `narrows a picked library filter instead of widening it`() {
        assertEquals(listOf(include("2")), restricted(include("2,3")))
    }

    @Test
    fun `leaves the query alone when there is nothing to narrow to`() {
        assertEquals(listOf(include("3")), restricted(include("3")))
        assertEquals(emptyList<FilterStatementDto>(), restricted(allowed = emptyList()))
    }
}
