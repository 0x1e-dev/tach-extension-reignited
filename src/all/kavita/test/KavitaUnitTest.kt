package eu.kanade.tachiyomi.extension.all.kavita

import android.widget.EditText
import android.widget.Toast
import androidx.preference.EditTextPreference
import androidx.preference.PreferenceScreen
import eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterType
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterCombination
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterComparison
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterField
import eu.kanade.tachiyomi.extension.all.kavita.dto.FilterV2Dto
import eu.kanade.tachiyomi.extension.all.kavita.dto.LibraryTypeEnum
import eu.kanade.tachiyomi.extension.all.kavita.dto.PersonRole
import eu.kanade.tachiyomi.extension.all.kavita.dto.RelatedSeriesItem
import eu.kanade.tachiyomi.extension.all.kavita.dto.SeriesDetailPlusDto
import eu.kanade.tachiyomi.extension.all.kavita.dto.SortFieldEnum
import eu.kanade.tachiyomi.extension.all.kavita.dto.applyHideEpub
import eu.kanade.tachiyomi.extension.all.kavita.dto.toFilterField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class FilterDtoTest {
    @Test
    fun `blank values and empty lists add nothing`() {
        val dto = FilterV2Dto()

        dto.addStatement(FilterComparison.Equal, FilterField.SeriesName, " ")
        dto.addStatement(FilterComparison.Contains, FilterField.Genres, emptyList<Int>())

        assertTrue(dto.statements.isEmpty())
    }

    @Test
    fun `lists are joined and triples become include and exclude statements`() {
        val dto = FilterV2Dto()

        dto.addStatement(FilterComparison.Contains, FilterField.Genres, listOf(1, 2))
        dto.addContainsNotTriple(listOf(Triple(FilterField.Tags, listOf<Any>(3), listOf(4, 5))))
        dto.addPeople(listOf(FilterField.Writers to listOf(6), FilterField.Editor to emptyList()))

        assertEquals(
            listOf("1,2", "3", "4,5", "6"),
            dto.statements.map { it.value },
        )
        assertEquals(
            listOf(FilterComparison.Contains, FilterComparison.Contains, FilterComparison.NotContains, FilterComparison.MustContains).map { it.type },
            dto.statements.map { it.comparison },
        )
    }

    @Test
    fun `epubs are hidden only when everything must match`() {
        val all = FilterV2Dto()
        all.applyHideEpub(true)
        val any = FilterV2Dto(combination = FilterCombination.Or.ordinal)
        any.applyHideEpub(true)
        val shown = FilterV2Dto()
        shown.applyHideEpub(false)

        assertEquals(1, all.statements.size)
        assertTrue(any.statements.isEmpty())
        assertTrue(shown.statements.isEmpty())
    }

    @Test
    fun `enums are found by their wire value`() {
        assertEquals(SortFieldEnum.SortName, SortFieldEnum.fromInt(1))
        assertNull(SortFieldEnum.fromInt(999))
        assertEquals(FilterField.Genres, FilterField.fromType(FilterField.Genres.type))
        assertNull(FilterField.fromType(-5))
    }

    @Test
    fun `every person role maps to a filter field`() {
        PersonRole.values().forEach { role ->
            assertEquals(role, PersonRole.fromId(role.id))
            assertTrue(role.toString(), role.toFilterField() != null)
        }
        assertNull(PersonRole.fromId(99))
    }
}

class DtoTest {
    @Test
    fun `the library name falls back to the series`() {
        val withName = SeriesDetailPlusDto(libraryName = "Own")
        val without = SeriesDetailPlusDto(libraryName = "")

        assertEquals("Own", withName.getLibraryName(series(1, "S", library = "Other")))
        assertEquals("Other", without.getLibraryName(series(1, "S", library = "Other")))
        assertNull(without.getLibraryName(null))
    }

    @Test
    fun `related items link to the series and keep absolute covers`() {
        val api = RelatedSeriesItem(id = 4, name = "N", coverImage = "https://img/c.png", libraryId = 1)
        val http = RelatedSeriesItem(id = 4, name = "N", coverImage = "http://img/c.png", libraryId = 1)
        val local = RelatedSeriesItem(id = 4, name = "N", coverImage = "cover.png", libraryId = 1)
        val none = RelatedSeriesItem(id = 4, name = "N", libraryId = 1)

        assertEquals("https://img/c.png", api.toSManga("b", "a", "k").thumbnail_url)
        assertEquals("http://img/c.png", http.toSManga("b", "a", "k").thumbnail_url)
        assertEquals("a/image/series-cover?seriesId=4&apiKey=k", local.toSManga("b", "a", "k").thumbnail_url)
        assertEquals("a/image/series-cover?seriesId=4&apiKey=k", none.toSManga("b", "a", "k").thumbnail_url)
        assertEquals("b/Series/4", none.toSManga("b", "a", "k").url)
    }

    @Test
    fun `chapter types follow the numbers and the library`() {
        val normal = chapterDto(number = "5")
        val sfv = chapterDto(number = "-100000", min = -100000.0)
        val special = chapterDto(number = "0", min = SPECIAL)

        assertEquals(ChapterType.Special, ChapterType.of(normal, volumeDto(min = SPECIAL)))
        assertEquals(ChapterType.Special, ChapterType.of(special, volumeDto(min = 1.0)))
        assertEquals(ChapterType.Issue, ChapterType.of(normal, volumeDto(min = UNNUMBERED_VOLUME), LibraryTypeEnum.Comic))
        assertEquals(ChapterType.Issue, ChapterType.of(normal, volumeDto(min = UNNUMBERED_VOLUME), LibraryTypeEnum.ComicVine))
        assertEquals(ChapterType.Chapter, ChapterType.of(normal, volumeDto(min = UNNUMBERED_VOLUME), LibraryTypeEnum.Manga))
        assertEquals(ChapterType.Chapter, ChapterType.of(normal, volumeDto(min = UNNUMBERED_VOLUME)))
        assertEquals(ChapterType.SingleFileVolume, ChapterType.of(sfv, volumeDto(min = 2.0)))
        assertEquals(ChapterType.Regular, ChapterType.of(normal, volumeDto(min = 2.0)))
        assertEquals(ChapterType.Issue, ChapterType.of(normal, volumeDto(min = 0.0), LibraryTypeEnum.Comic))
        assertEquals(ChapterType.Chapter, ChapterType.of(normal, volumeDto(min = 0.0)))
    }

    @Test
    fun `a cover is known from its flag or its path`() {
        assertTrue(chapterDto(hasCover = true).hasCover)
        assertFalse(chapterDto(hasCover = false).copy(coverImage = "x").hasCover)
        assertTrue(chapterDto(hasCover = null).copy(coverImage = "x").hasCover)
        assertFalse(chapterDto(hasCover = null).hasCover)
    }

    @Test
    fun `filters describe themselves`() {
        assertEquals("Any", UserRating().toString())
        assertEquals("1 star", UserRating().apply { state = 1 }.toString())
        assertEquals("3 stars", UserRating().apply { state = 3 }.toString())
        assertEquals("Special Lists", SpecialListFilter().name)
        assertEquals("People", PeopleHeaderFilter("People").name)
        PeopleSeparatorFilter()
        UserRatingSeparator()
    }
}

class OpdsParserTest {
    private fun bad(raw: String) = runCatching { OpdsUrlParser.parse(raw) }.exceptionOrNull()

    @Test
    fun `malformed addresses are told apart`() {
        assertTrue(bad("") is OpdsUrlParser.ParseException.BadForm)
        assertTrue(bad("host/api/opds/key") is OpdsUrlParser.ParseException.MissingScheme)
        assertTrue(bad("http://host/other") is OpdsUrlParser.ParseException.BadForm)
        assertTrue(bad("http://host/api/opds/") is OpdsUrlParser.ParseException.BadForm)
        assertTrue(bad("http://host/api/opds/a/b") is OpdsUrlParser.ParseException.BadForm)
        assertTrue(bad("http://ho?st/api/opds/key") is OpdsUrlParser.ParseException.BadForm)
        assertTrue(bad("http://ho#st/api/opds/key") is OpdsUrlParser.ParseException.BadForm)
        assertTrue(bad("http://ex ample/api/opds/key") is OpdsUrlParser.ParseException.InvalidUrl)
    }

    @Test
    fun `a good address is normalised`() {
        val parsed = OpdsUrlParser.parse(" http://user:pw@host:8080//kavita/api/opds/key?x=1 ")

        assertEquals("http://host:8080/kavita", parsed.serverBase)
        assertEquals("key", parsed.apiKey)
        assertFalse(parsed.apiUrl.contains("pw"))
    }

    @Test
    fun `redirects are only followed for the same host and the same endpoint`() {
        val request = "http://localhost:8080/api/Plugin/authenticate?apiKey=k"
        val resolve = { loc: String -> OpdsUrlParser.resolveRedirectedApiUrl(request, loc) }

        assertEquals("http://localhost:8080/kavita/api", resolve("/kavita/api/Plugin/authenticate"))
        assertEquals("http://localhost:8080/kavita/api", resolve("http://LOCALHOST:8080/kavita/api/Plugin/authenticate"))
        assertNull(resolve(" "))
        assertNull(resolve("http://[bad"))
        assertNull(resolve("http://other:8080/api/Plugin/authenticate"))
        assertNull(resolve("/api/Other"))
        assertNull(resolve("/Plugin/authenticate"))
        assertEquals("http://localhost:8080", resolve("http://localhost:8080//Plugin/authenticate"))
        assertNull(OpdsUrlParser.resolveRedirectedApiUrl("nonsense", "/x"))
        assertNull(OpdsUrlParser.resolveRedirectedApiUrl("https://h/api/Plugin/authenticate", "http://h/api/Plugin/authenticate"))
    }

    @Test
    fun `the authenticate url is built even from a poor base`() {
        assertEquals("http://h/api/Plugin/authenticate?apiKey=k&pluginName=Tachiyomi-Kavita", OpdsUrlParser.buildAuthenticateUrl("http://h/api/", "k"))
        assertEquals("not a url/Plugin/authenticate?apiKey=k&pluginName=Tachiyomi-Kavita", OpdsUrlParser.buildAuthenticateUrl("not a url", "k"))
    }
}

class CustomHeadersTest {
    @Test
    fun `invalid header names and values are rejected with their line`() {
        assertEquals(1, (parseCustomHttpHeaders("Bad Name: x") as CustomHeadersParse.Error).line)
        assertEquals(2, (parseCustomHttpHeaders("A: b\nX-Bad: \u0001") as CustomHeadersParse.Error).line)
        assertEquals(1, (parseCustomHttpHeaders(": nameless") as CustomHeadersParse.Error).line)
        assertEquals(1, (parseCustomHttpHeaders("no colon") as CustomHeadersParse.Error).line)
        assertFalse(isValidCustomHttpHeaders("Host: x"))
        assertTrue(isValidCustomHttpHeaders("# only a note"))
    }

    @Test
    fun `the last value of a repeated header wins`() {
        val ok = parseCustomHttpHeaders("X-A: 1\nX-A: 2") as CustomHeadersParse.Ok

        assertEquals("2", ok.headers["X-A"])
    }

    private fun editable(text: String) =
        Proxy.newProxyInstance(javaClass.classLoader, arrayOf(android.text.Editable::class.java)) { _, m, _ ->
            if (m.name == "toString") text else null
        } as android.text.Editable

    @Test
    fun `a restart is asked for only when the new value is valid`() {
        Toast.shown.clear()
        val screen = PreferenceScreen()
        screen.addEditTextPreference(title = "T", default = "", summary = "S", validate = { it == "ok" }, restartRequired = true)
        val pref = screen.preferences.single() as EditTextPreference

        assertFalse(pref.userChanges("nope"))
        assertTrue(Toast.shown.none { it.startsWith("Restart Mihon") })
        assertTrue(pref.userChanges("ok"))
        assertTrue(Toast.shown.any { it.startsWith("Restart Mihon") })
        assertEquals("T", pref.key)
    }

    @Test
    fun `without validation or an input type the dialog is left alone`() {
        val screen = PreferenceScreen()
        screen.addEditTextPreference(title = "T", default = "d", summary = "S")
        val pref = screen.preferences.single() as EditTextPreference
        val edit = EditText()

        pref.bindListener!!.onBindEditText(edit)

        assertEquals(0, edit.inputType)
        assertTrue(edit.watchers.isEmpty())
        assertTrue(pref.userChanges("anything"))
    }

    @Test
    fun `validation works even when the dialog has no button`() {
        val screen = PreferenceScreen()
        screen.addEditTextPreference(title = "T", default = "", summary = "S", validate = { false }, validationMessage = "bad")
        val pref = screen.preferences.single() as EditTextPreference
        val edit = EditText()
        pref.bindListener!!.onBindEditText(edit)

        edit.watchers.single().afterTextChanged(editable("x"))

        assertEquals("bad", edit.error)
    }

    @Test
    fun `dates parse as utc and nonsense is zero`() {
        assertEquals(1577934245000L, parseDateSafe("2020-01-02T03:04:05"))
        assertEquals(0L, parseDateSafe("nope"))
        assertNull(null as String?)
    }
}
