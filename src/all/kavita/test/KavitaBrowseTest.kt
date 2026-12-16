package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterComparison
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterField
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterStatementDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterV2Dto
import eu.kanade.tachiyomi.source.model.Filter
import eu.kanade.tachiyomi.source.model.FilterList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.decodeFromString
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class KavitaBrowseTest {
    private val fx = Fixture()

    @After
    fun tearDown() = fx.close()

    private val epubHidden = FilterStatementDto(FilterComparison.NotContains.type, FilterField.Formats.type, "3")

    private fun lastBody(path: String): FilterV2Dto = testJson.decodeFromString(fx.requestsTo(path).last().bodyText())

    private fun stmt(
        comparison: FilterComparison,
        field: FilterField,
        value: String,
    ) = FilterStatementDto(comparison.type, field.type, value)

    @Test
    fun `popular sorts by user rating and hides epubs`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1, "A")) }

        val page = runBlocking { fx.source().getPopularManga(1) }

        assertEquals(listOf("A"), page.mangas.map { it.title })
        assertFalse(page.hasNextPage)
        val body = lastBody("/api/series/all-v2")
        assertEquals(10, body.sortOptions.sortField)
        assertFalse(body.sortOptions.isAscending)
        assertEquals(listOf(epubHidden), body.statements)
        assertTrue(fx.requestsTo("/api/series/all-v2").last().requestUrl.toString().contains("pageNumber=1&pageSize=20"))
    }

    @Test
    fun `popular shows epubs when asked to and reports a next page`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1), pagination = TWO_PAGES) }
        fx.prefs().edit().putBoolean("showEpub", true).commit()

        val page = runBlocking { fx.source().getPopularManga(1) }

        assertTrue(page.hasNextPage)
        assertTrue(lastBody("/api/series/all-v2").statements.isEmpty())
    }

    @Test
    fun `latest sorts by last chapter added`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1, "A")) }

        val page = runBlocking { fx.source().getLatestUpdates(1) }

        assertEquals(listOf("A"), page.mangas.map { it.title })
        assertEquals(4, lastBody("/api/series/all-v2").sortOptions.sortField)
        assertEquals(listOf(epubHidden), lastBody("/api/series/all-v2").statements)
    }

    @Test
    fun `latest shows epubs when asked to`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1)) }
        fx.prefs().edit().putBoolean("showEpub", true).commit()

        runBlocking { fx.source().getLatestUpdates(1) }

        assertTrue(lastBody("/api/series/all-v2").statements.isEmpty())
    }

    @Test
    fun `a failing server is reported with its status`() {
        fx.json("POST", "/api/series/all-v2", "{}", code = 503)

        val e = runCatching { runBlocking { fx.source().getPopularManga(1) } }.exceptionOrNull()

        assertTrue(e is IOException)
        assertTrue(e!!.message!!.startsWith("Http Error: 503"))
    }

    @Test
    fun `an answer that is not a series list asks the user to check the version`() {
        fx.json("POST", "/api/series/all-v2", """{"unexpected":true}""")
        val source = fx.source()

        val e = runCatching { runBlocking { source.getPopularManga(1) } }.exceptionOrNull()

        assertTrue(e is IOException)
        assertEquals(source.intl["check_version"], e!!.message)
    }

    @Test
    fun `feed only shows the allowed libraries`() {
        fx.route("POST", "/api/series/all-v2") {
            seriesResponse(series(1, "In", library = "Manga"), series(2, "Out", library = "Comics", libraryId = 2))
        }
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Manga")).commit()

        val page = runBlocking { fx.source().getPopularManga(1) }

        assertEquals(listOf("In"), page.mangas.map { it.title })
    }

    @Test
    fun `feed filtered down to nothing is empty and not an error`() {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1, "Out", library = "Comics", libraryId = 2)) }
        fx.prefs().edit().putStringSet("allowedLibrariesFeed", setOf("Manga")).commit()

        val page = runBlocking { fx.source().getPopularManga(1) }

        assertTrue(page.mangas.isEmpty())
    }

    // --- search ---------------------------------------------------------------------------

    private fun search(
        query: String = "",
        filters: FilterList = FilterList(),
        prepare: (Kavita) -> Unit = {},
    ): FilterV2Dto {
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1)) }
        fx.route("POST", "/api/want-to-read/v2") { seriesResponse(series(1)) }
        val source = fx.source()
        prepare(source)
        runBlocking { source.getSearchManga(1, query, filters) }
        return lastBody("/api/series/all-v2")
    }

    @Test
    fun `a plain query matches the series name`() {
        val body = search("berserk")

        assertEquals(1, body.sortOptions.sortField)
        assertTrue(body.sortOptions.isAscending)
        assertEquals(listOf(stmt(FilterComparison.Matches, FilterField.SeriesName, "berserk"), epubHidden), body.statements)
    }

    @Test
    fun `the artist prefix searches the artist roles and people`() {
        val body = search("artist: Miura")

        val fields = body.statements.filter { it.value == "Miura" }
        assertEquals(
            listOf(FilterField.CoverArtist, FilterField.Penciller, FilterField.Inker, FilterField.Colorist, FilterField.People).map { it.type },
            fields.map { it.field },
        )
        assertTrue(fields.all { it.comparison == FilterComparison.Contains.type })
    }

    @Test
    fun `the people prefix searches every role`() {
        val body = search("people: Oda")

        assertEquals(11, body.statements.count { it.value == "Oda" })
        assertTrue(body.statements.any { it.field == FilterField.Publisher.type })
    }

    @Test
    fun `a prefix without a name adds no statement`() {
        assertEquals(listOf(epubHidden), search("artist:").statements)
        assertEquals(listOf(epubHidden), search("people:  ").statements)
    }

    @Test
    fun `search shows epubs when asked to`() {
        fx.prefs().edit().putBoolean("showEpub", true).commit()

        assertTrue(search().statements.isEmpty())
    }

    @Test
    fun `want to read goes to its own endpoint`() {
        fx.route("POST", "/api/want-to-read/v2") { seriesResponse(series(1)) }
        val source = fx.source()
        val filters = source.getFilterList()
        (filters.first { it is SpecialListFilter } as SpecialListFilter).state = 1

        runBlocking { source.getSearchManga(1, "", filters) }

        assertEquals(1, fx.requestsTo("/api/want-to-read/v2").size)
        assertTrue(fx.requestsTo("/api/series/all-v2").isEmpty())
    }

    private fun filtersAfterMetadata(
        setup: Fixture.() -> Unit,
        prepare: (FilterList) -> Unit,
        query: String = "",
    ): FilterV2Dto {
        fx.setup()
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1)) }
        fx.prefs().edit().putBoolean("showEpub", true).commit()
        val source = fx.source()
        fx.awaitMetadata()
        val filters = source.getFilterList()
        prepare(filters)
        runBlocking { source.getSearchManga(1, query, filters) }
        return lastBody("/api/series/all-v2")
    }

    private inline fun <reified G : Filter.Group<*>> FilterList.group(): G = filterIsInstance<G>().single()

    private fun Filter.Group<*>.set(
        index: Int,
        value: Any,
    ) {
        @Suppress("UNCHECKED_CAST")
        (state[index] as Filter<Any>).state = value
    }

    @Test
    fun `sort status rating and release years`() {
        val body =
            filtersAfterMetadata({ metadata() }, { f ->
                (f.filterIsInstance<Filter.Sort>().single()).state = Filter.Sort.Selection(2, false)
                f.group<StatusFilterGroup>().state[0].state = 2
                f.filterIsInstance<UserRating>().single().state = 3
                f.group<ReleaseYearRangeGroup>().apply {
                    set(0, "1990")
                    set(1, "2000")
                }
            })

        assertEquals(3, body.sortOptions.sortField)
        assertFalse(body.sortOptions.isAscending)
        assertEquals(
            listOf(
                stmt(FilterComparison.GreaterThanEqual, FilterField.ReadProgress, "1"),
                stmt(FilterComparison.LessThanEqual, FilterField.ReadProgress, "99"),
                stmt(FilterComparison.GreaterThanEqual, FilterField.ReleaseYear, "1990"),
                stmt(FilterComparison.LessThanEqual, FilterField.ReleaseYear, "2000"),
                stmt(FilterComparison.GreaterThanEqual, FilterField.UserRating, "3"),
            ),
            body.statements,
        )
    }

    @Test
    fun `status unread and read`() {
        val unread = filtersAfterMetadata({ metadata() }, { it.group<StatusFilterGroup>().state[0].state = 1 })
        val read = filtersAfterMetadata({ metadata() }, { it.group<StatusFilterGroup>().state[0].state = 3 })
        val any = filtersAfterMetadata({ metadata() }, { it.group<StatusFilterGroup>().state[0].state = 0 })

        assertEquals(listOf(stmt(FilterComparison.Equal, FilterField.ReadProgress, "0")), unread.statements)
        assertEquals(listOf(stmt(FilterComparison.Equal, FilterField.ReadProgress, "100")), read.statements)
        assertTrue(any.statements.isEmpty())
    }

    @Test
    fun `genres tags age ratings collections languages and libraries include and exclude`() {
        val body =
            filtersAfterMetadata(
                {
                    metadata(
                        genres = """[{"id":1,"title":"Action"},{"id":2,"title":"Drama"}]""",
                        tags = """[{"id":3,"title":"Tag A"},{"id":4,"title":"Tag B"}]""",
                        ageRatings = """[{"value":5,"title":"Teen"},{"value":6,"title":"Adult"}]""",
                        collections = """[{"id":7,"title":"Coll A"},{"id":8,"title":"Coll B"}]""",
                        languages = """[{"isoCode":"en","title":"English"},{"isoCode":"pl","title":"Polish"}]""",
                        libraries = """[{"id":9,"name":"Manga","type":0},{"id":10,"name":"Comics","type":1}]""",
                    )
                },
                { f ->
                    val inc = Filter.TriState.STATE_INCLUDE
                    val exc = Filter.TriState.STATE_EXCLUDE
                    f.group<GenreFilterGroup>().apply {
                        set(0, inc)
                        set(1, exc)
                    }
                    f.group<TagFilterGroup>().apply {
                        set(0, inc)
                        set(1, exc)
                    }
                    f.group<AgeRatingFilterGroup>().apply {
                        set(0, inc)
                        set(1, exc)
                    }
                    f.group<CollectionFilterGroup>().apply {
                        set(0, inc)
                        set(1, exc)
                    }
                    f.group<LanguageFilterGroup>().apply {
                        set(0, inc)
                        set(1, exc)
                    }
                    f.group<LibrariesFilterGroup>().apply {
                        set(0, inc)
                        set(1, exc)
                    }
                },
            )

        val c = FilterComparison.Contains
        val n = FilterComparison.NotContains
        assertEquals(
            listOf(
                stmt(c, FilterField.Genres, "1"),
                stmt(n, FilterField.Genres, "2"),
                stmt(c, FilterField.Tags, "3"),
                stmt(n, FilterField.Tags, "4"),
                stmt(c, FilterField.CollectionTags, "7"),
                stmt(n, FilterField.CollectionTags, "8"),
                stmt(c, FilterField.Libraries, "9"),
                stmt(n, FilterField.Libraries, "10"),
                stmt(c, FilterField.Languages, "en"),
                stmt(n, FilterField.Languages, "pl"),
                stmt(c, FilterField.AgeRating, "5"),
                stmt(n, FilterField.AgeRating, "6"),
            ),
            body.statements,
        )
    }

    @Test
    fun `publication status and editor and publisher people`() {
        val body =
            filtersAfterMetadata(
                {
                    metadata(
                        pubStatus = """[{"value":0,"title":"Ongoing"},{"value":1,"title":"Hiatus"},{"value":2,"title":"Completed"},{"value":3,"title":"Cancelled"},{"value":4,"title":"Ended"},{"value":9,"title":"Other"}]""",
                        people = """[{"id":1,"name":"Ed","role":6},{"id":2,"name":"Pub","role":7}]""",
                    )
                },
                { f ->
                    val pub = f.group<PubStatusFilterGroup>()
                    (0..5).forEach { pub.set(it, true) }
                },
            )

        assertEquals(
            listOf("0", "1", "2", "3", "4"),
            body.statements.filter { it.field == FilterField.PublicationStatus.type }.map { it.value },
        )
    }

    @Test
    fun `people filters use the matching role`() {
        val extra =
            listOf(
                WriterPeopleFilterGroup(listOf(WriterPeopleFilter("W").also { it.state = true }, WriterPeopleFilter("Skip"))),
                PencillerPeopleFilterGroup(listOf(PencillerPeopleFilter("P").also { it.state = true })),
                InkerPeopleFilterGroup(listOf(InkerPeopleFilter("I").also { it.state = true })),
                ColoristPeopleFilterGroup(listOf(ColoristPeopleFilter("Co").also { it.state = true })),
                LettererPeopleFilterGroup(listOf(LettererPeopleFilter("L").also { it.state = true })),
                CoverArtistPeopleFilterGroup(listOf(CoverArtistPeopleFilter("CA").also { it.state = true })),
                EditorPeopleFilterGroup(listOf(EditorPeopleFilter("Ed").also { it.state = true }, EditorPeopleFilter("Unknown").also { it.state = true })),
                PublisherPeopleFilterGroup(listOf(PublisherPeopleFilter("Pub").also { it.state = true }, PublisherPeopleFilter("Unknown").also { it.state = true })),
                CharacterPeopleFilterGroup(listOf(CharacterPeopleFilter("Ch").also { it.state = true })),
                TranslatorPeopleFilterGroup(listOf(TranslatorPeopleFilter("T").also { it.state = true })),
            )
        val body =
            filtersAfterMetadata(
                { metadata(people = """[{"id":1,"name":"Ed","role":6},{"id":2,"name":"Pub","role":7}]""") },
                {},
            )
        // The metadata above only had to load; now search with the hand-built groups.
        val source = fx.sources.single()
        runBlocking { source.getSearchManga(1, "", FilterList(extra)) }
        val sent = lastBody("/api/series/all-v2")

        val m = FilterComparison.Matches
        val c = FilterComparison.Contains
        assertTrue(body.statements.isEmpty())
        assertEquals(
            listOf(
                stmt(c, FilterField.Editor, "Ed"),
                stmt(c, FilterField.Publisher, "Pub"),
                stmt(m, FilterField.Writers, "W"),
                stmt(m, FilterField.Penciller, "P"),
                stmt(m, FilterField.Inker, "I"),
                stmt(m, FilterField.Colorist, "Co"),
                stmt(m, FilterField.Letterer, "L"),
                stmt(m, FilterField.CoverArtist, "CA"),
                stmt(m, FilterField.Editor, "Ed"),
                stmt(m, FilterField.Editor, "Unknown"),
                stmt(m, FilterField.Publisher, "Pub"),
                stmt(m, FilterField.Publisher, "Unknown"),
                stmt(m, FilterField.Characters, "Ch"),
                stmt(m, FilterField.Translators, "T"),
            ),
            sent.statements,
        )
    }

    @Test
    fun `formats become contains statements and unknown names are ignored`() {
        val formats =
            FormatsFilterGroup(
                listOf("Image", "Archive", "Pdf", "Epub", "Unknown", "Other").map { FormatFilter(it).also { f -> f.state = true } } +
                    FormatFilter("Off"),
            )

        val body = search(filters = FilterList(formats))

        assertEquals(
            listOf("0", "1", "4", "3", "2"),
            body.statements.filter { it.comparison == FilterComparison.Contains.type && it.field == FilterField.Formats.type }.map { it.value },
        )
    }

    @Test
    fun `standalone and unknown filters are skipped`() {
        val filters =
            FilterList(
                object : Filter.CheckBox("c", true) {},
                object : Filter.Text("t", "x") {},
                object : Filter.TriState("s", Filter.TriState.STATE_INCLUDE) {},
                Filter.Header("h"),
                Filter.Separator("sep"),
                object : Filter.Group<String>("g", listOf("a")) {},
                object : Filter.Select<String>("sel", arrayOf("a")) {},
            )

        val body = search(filters = filters)

        assertEquals(listOf(epubHidden), body.statements)
    }

    // --- smart filters ----------------------------------------------------------------------

    @Test
    fun `a smart filter is decoded by the server and used for the search`() {
        fx.metadata(smartFilters = """[{"id":1,"name":"Mine","filter":"enc-1"}]""")
        fx.json("POST", "/api/filter/decode", """{"statements":[{"comparison":0,"field":1,"value":"x"}],"combination":1}""")
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1)) }
        val source = fx.source()
        fx.awaitMetadata()
        val filters = source.getFilterList()
        filters.filterIsInstance<SmartFiltersFilter>().single().state = 1

        runBlocking { source.getSearchManga(1, "", filters) }

        assertTrue(fx.requestsTo("/api/filter/decode").single().bodyText().contains("enc-1"))
        assertEquals(listOf(stmt(FilterComparison.Equal, FilterField.SeriesName, "x"), epubHidden), lastBody("/api/series/all-v2").statements)
    }

    @Test
    fun `a smart filter combined with want to read uses the want to read endpoint`() {
        fx.metadata(smartFilters = """[{"id":1,"name":"Mine","filter":"enc-1"}]""")
        fx.json("POST", "/api/filter/decode", """{"statements":[],"combination":0}""")
        fx.route("POST", "/api/want-to-read/v2") { seriesResponse(series(1)) }
        val source = fx.source()
        fx.awaitMetadata()
        val filters = source.getFilterList()
        filters.filterIsInstance<SmartFiltersFilter>().single().state = 1
        filters.filterIsInstance<SpecialListFilter>().single().state = 1

        runBlocking { source.getSearchManga(1, "", filters) }

        val sent = testJson.decodeFromString<FilterV2Dto>(fx.requestsTo("/api/want-to-read/v2").single().bodyText())
        assertTrue("match-any filters keep epubs", sent.statements.isEmpty())
    }

    @Test
    fun `a smart filter the server cannot decode is reported`() {
        fx.metadata(smartFilters = """[{"id":1,"name":"Mine","filter":"enc-1"}]""")
        fx.json("POST", "/api/filter/decode", "{}", code = 500)
        val source = fx.source()
        fx.awaitMetadata()
        val filters = source.getFilterList()
        filters.filterIsInstance<SmartFiltersFilter>().single().state = 1

        val e = runCatching { runBlocking { source.getSearchManga(1, "", filters) } }.exceptionOrNull()

        assertTrue(e is IOException)
        assertEquals(source.intl["version_exceptions_smart_filter"], e!!.message)
    }

    // --- metadata ---------------------------------------------------------------------------

    @Test
    fun `filters are empty until the metadata is loaded`() {
        val source = fx.source(configured = false)

        val filters = source.getFilterList()

        assertTrue(filters.group<GenreFilterGroup>().state.isEmpty())
        assertEquals(1, filters.filterIsInstance<SmartFiltersFilter>().single().values.size)
    }

    @Test
    fun `a failed metadata endpoint is retried by the next search`() {
        fx.metadata()
        fx.json("GET", "/api/Metadata/genres", "{}", code = 500)
        fx.route("POST", "/api/series/all-v2") { seriesResponse(series(1)) }
        val source = fx.source()
        fx.awaitMetadata()
        val loadsBefore = fx.requestsTo("/api/Metadata/genres").size
        fx.json("GET", "/api/Metadata/genres", """[{"id":1,"title":"Action"}]""")

        runBlocking { source.getSearchManga(1, "q", FilterList()) }
        waitFor { fx.requestsTo("/api/Metadata/genres").size > loadsBefore }
        waitFor { source.getFilterList().group<GenreFilterGroup>().state.isNotEmpty() }

        assertEquals("Action", source.getFilterList().group<GenreFilterGroup>().state.single().name)
    }

    @Test
    fun `search without a configured server fails`() {
        val source = fx.source(configured = false)

        val e = runCatching { runBlocking { source.getSearchManga(1, "q", FilterList()) } }.exceptionOrNull()

        assertTrue(e != null)
    }
}
