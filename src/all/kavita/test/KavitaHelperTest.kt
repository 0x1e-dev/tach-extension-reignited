package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.extension.all.kavita.KavitaHelper.ChapterTemplateVariables
import eu.kanade.tachiyomi.extension.all.kavita.KavitaHelper.ChapterTitleContext
import eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterType
import eu.kanade.tachiyomi.extension.all.kavita.dto.LibraryTypeEnum
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KavitaHelperTest {
    private val helper = KavitaHelper()

    private fun String?.plain() = this!!.replace("\u200B", "")

    private fun response(pagination: String?): Response =
        Response
            .Builder()
            .request(Request.Builder().url("http://localhost/").build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .apply { if (pagination != null) header("Pagination", pagination) }
            .build()

    @Test
    fun `next page comes from the pagination header`() {
        assertFalse(helper.hasNextPage(response(null)))
        assertFalse(helper.hasNextPage(response("")))
        assertTrue(helper.hasNextPage(response(TWO_PAGES)))
        assertFalse(helper.hasNextPage(response(ONE_PAGE)))
    }

    @Test
    fun `ids are read from the end of a url`() {
        assertEquals(12, helper.getIdFromUrl("http://x/api/Series/12"))
        assertEquals(12, helper.getIdFromUrl("/Series/12?readingListId=3"))
        assertEquals(12, helper.getIdFromUrl("/Series/12#top"))
        assertEquals(-1, helper.getIdFromUrl("/Series/abc"))
        assertEquals(5, helper.extractSeriesIdFromUrl("/Series/5"))
        assertNull(helper.extractSeriesIdFromUrl("/Series/x"))
        assertEquals(3, helper.parseStringToIntSafely("3"))
        assertNull(helper.parseStringToIntSafely("x"))
        assertNull(helper.parseStringToIntSafely(null))
    }

    @Test
    fun `a series becomes a manga with a cover url`() {
        val manga = helper.createSeriesDto(series(4, "Four"), "http://h/api", "KEY")

        assertEquals("http://h/api/Series/4", manga.url)
        assertEquals("Four", manga.title)
        assertEquals("http://h/api/image/series-cover?seriesId=4&apiKey=KEY", manga.thumbnail_url)
    }

    @Test
    fun `series are remembered by id until cleared`() {
        helper.seriesMap.addSeries(series(4, "Four"))

        assertEquals("Four", helper.seriesMap.getSeries(4)!!.name)
        helper.seriesMap.clear()
        assertNull(helper.seriesMap.getSeries(4))
    }

    @Test
    fun `numbers are formatted without noise`() {
        assertEquals("2", helper.removeTrailingZero(2.0))
        assertEquals("1.5", helper.removeTrailingZero(1.5))
        assertEquals("0.0001", helper.removeTrailingZero(0.0001))
        assertEquals("1", helper.formatVolumeNumber(volumeDto(min = 1.0)))
        assertEquals("1-3", helper.formatVolumeNumber(volumeDto(min = 1.0, max = 3.0)))
        assertEquals("05", helper.formatChapterNumber(chapterDto(number = "5")))
        assertEquals("1.5", helper.formatChapterNumber(chapterDto(number = "1.5")))
        assertEquals("1-3", helper.formatChapterNumber(chapterDto(number = "1-3", min = 1.0, max = 3.0)))
        assertEquals("005", helper.formatChapterNumber(chapterDto(number = "5"), padLength = 3))
    }

    @Test
    fun `chapter urls lose their markers`() {
        assertEquals("12", helper.cleanChapterUrl("12_x"))
        assertEquals("12", helper.cleanChapterUrl("12?split=2"))
        assertEquals("12", helper.cleanChapterUrl("12"))
    }

    // --- cleanChapterTitle ------------------------------------------------------------------

    private fun clean(
        title: String,
        manga: String = "",
        webtoon: Boolean = false,
    ) = helper.cleanChapterTitle(title, ChapterTitleContext(mangaTitle = manga, isWebtoon = webtoon))

    @Test
    fun `titles that start with a number and a dot are left alone`() {
        assertEquals("12. It's my fate", clean("12. It's my fate", "Fate"))
    }

    @Test
    fun `the series name is removed from the title`() {
        assertEquals("The Beginning", clean("Berserk - The Beginning", "Berserk"))
        assertEquals("Intro", helper.cleanChapterTitle("Intro", null))
    }

    @Test
    fun `volume words are shortened when there is more text`() {
        assertEquals("Vol. 02 The Start", clean("Volume 2 The Start"))
        assertEquals("Volume 02", clean("Volume 2"))
        assertEquals("S. 02 The Start", clean("Volume 2 The Start", webtoon = true))
        assertEquals("Season 02", clean("Volume 2", webtoon = true))
        assertEquals("Vol. 03 The Start", clean("Vol 3 The Start"))
        assertEquals("Volume 3", clean("Vol 3"))
        assertEquals("S. 03 The Start", clean("Vol 3 The Start", webtoon = true))
        assertEquals("Season 03", clean("Vol 3", webtoon = true))
    }

    @Test
    fun `chapter words are shortened when there is more text`() {
        assertEquals("Ch. 05 Boss", clean("Chapter 5 Boss"))
        assertEquals("Chapter 05", clean("Chapter 5"))
        assertEquals("Ep. 05 Boss", clean("Chapter 5 Boss", webtoon = true))
        assertEquals("Episode 05", clean("Chapter 5", webtoon = true))
        assertEquals("Ch. 07 Boss", clean("Ch 7 Boss"))
        assertEquals("Ep. 07 Boss", clean("Ch 7 Boss", webtoon = true))
        assertEquals("Episode 07", clean("Ch 7", webtoon = true))
        assertEquals("Chapter 7", clean("Ch 7"))
        assertEquals("Ep. 05 Boss", clean("Episode 5 Boss"))
        assertEquals("Episode 05", clean("Episode 5"))
        assertEquals("Ep. 09 Boss", clean("Ep 9 Boss"))
        assertEquals("Episode 9", clean("Ep 9"))
    }

    @Test
    fun `short c numbers are expanded only with more text`() {
        assertEquals("Ch. 12 Boss", clean("c12 Boss"))
        assertEquals("Ep. 12 Boss", clean("c12 Boss", webtoon = true))
        assertEquals("c12", clean("c12"))
        assertEquals("c12", clean("c12", webtoon = true))
    }

    @Test
    fun `plain numbering is dropped and an empty result keeps the original`() {
        assertEquals("The Boss", clean("05 - The Boss"))
        assertEquals("05", clean("05"))
        assertEquals("  ", clean("  "))
        assertEquals("Hello world", clean("Hello    world"))
    }

    @Test
    fun `numbering patterns are recognised`() {
        assertTrue(helper.hasNumberingPattern("Ch. 3"))
        assertTrue(helper.hasNumberingPattern("Episode 4"))
        assertTrue(helper.hasNumberingPattern("Vol. 2"))
        assertFalse(helper.hasNumberingPattern("Prologue"))
    }

    @Test
    fun `default titles depend on the type`() {
        val d = helper::defaultCleanTitle
        assertEquals("Episode 05", d(ChapterType.Regular, "05", "2", true))
        assertEquals("Volume 2 Chapter 05", d(ChapterType.Regular, "05", "2", false))
        assertEquals("Chapter 05", d(ChapterType.Regular, "05", "0", false))
        assertEquals("Chapter 01", d(ChapterType.Chapter, "", "0", false))
        assertEquals("Episode 05", d(ChapterType.Chapter, "05", "0", true))
        assertEquals("Issue #005", d(ChapterType.Issue, "5", "0", false))
        assertEquals("Season 3", d(ChapterType.SingleFileVolume, "", "3", true))
        assertEquals("Volume 3", d(ChapterType.SingleFileVolume, "", "3", false))
        assertEquals("Special 01", d(ChapterType.Special, "", "2", false))
        assertEquals("Special 7", d(ChapterType.Special, "7", "2", false))
    }

    @Test
    fun `webtoons are recognised from any field`() {
        assertTrue(helper.isWebtoonOrLongStrip(listOf("Webtoon"), emptyList()))
        assertTrue(helper.isWebtoonOrLongStrip(emptyList(), listOf(" Long Strip ")))
        assertTrue(helper.isWebtoonOrLongStrip(emptyList(), emptyList(), libraryName = "My Webtoons"))
        assertTrue(helper.isWebtoonOrLongStrip(emptyList(), emptyList(), format = "long strip"))
        assertTrue(helper.isWebtoonOrLongStrip(emptyList(), emptyList(), demographic = "webtoon"))
        assertTrue(helper.isWebtoonOrLongStrip(emptyList(), emptyList(), allTags = listOf("webtoon")))
        assertFalse(helper.isWebtoonOrLongStrip(listOf("Action"), listOf("Drama"), "Manga", "Manga", "Seinen", listOf("x")))
        assertTrue(helper.isWebtoonOrLongStrip(listOf("webtoon")))
        assertFalse(helper.isWebtoonOrLongStrip(listOf("action")))
    }

    @Test
    fun `demographic and formats are pulled out of genres and tags`() {
        val (demographic, formats, rest) =
            helper.extractDemographicAndFormat(
                genres = listOf("Action", "seinen", "Full Color"),
                tags = listOf("Drama", "Action", "Manhwa", "SEINEN"),
            )

        assertEquals("seinen", demographic)
        assertEquals(listOf("Full Color", "Manhwa"), formats)
        assertEquals(listOf("Action"), rest.first)
        assertEquals(listOf("Drama"), rest.second)
        assertEquals("Josei" to (listOf("A") to listOf("B")), helper.extractDemographic(listOf("A", "Josei"), listOf("B")).let { it.first to it.second })
        assertNull(helper.extractDemographic(listOf("A"), listOf("B")).first)
    }

    @Test
    fun `genre strings are grouped or sorted by preference`() {
        assertEquals(
            listOf("Type:Manga", "Demographic:Seinen", "Formats:Color", "Genres:Action", "Tags:Drama"),
            helper.buildGenreString("Manga", "Seinen", listOf("Color", " "), listOf("Action"), listOf("Drama"), groupTags = true),
        )
        assertEquals(emptyList<String>(), helper.buildGenreString("", null, emptyList(), emptyList(), emptyList(), groupTags = true))
        assertEquals(listOf("Action", "Color", "Drama"), helper.buildGenreString("Manga", "Seinen", listOf("Color"), listOf("Action", "Drama"), listOf("Drama"), groupTags = false))
    }

    @Test
    fun `dates are parsed as utc and bad input is zero`() {
        assertEquals(1577934245000L, helper.parseDateSafe("2020-01-02T03:04:05"))
        assertEquals(0L, helper.parseDateSafe("nope"))
        assertEquals(0L, helper.parseDateSafe(null))
        assertEquals(1577934245000L, parseDateSafe("2020-01-02T03:04:05"))
        assertEquals(0L, parseDateSafe("nope"))
        assertEquals(0L, parseDateSafe(null))
    }

    // --- templates --------------------------------------------------------------------------

    private fun vars(
        seriesName: String = "S",
        fileSize: Double = 0.0,
        pages: Int = 0,
    ) = ChapterTemplateVariables(
        type = "Chapter",
        number = "05",
        title = "T",
        pages = pages,
        fileSize = fileSize,
        volumeNumber = "2",
        cleanTitle = "Clean",
        seriesName = seriesName,
        libraryName = "Lib",
        formats = "CBZ",
        created = "c",
        releaseDate = "r",
    )

    @Test
    fun `a blank template gives a blank name`() {
        assertEquals("", helper.processChapterTemplate("  ", vars()))
    }

    @Test
    fun `every variable is replaced`() {
        val out =
            helper.processChapterTemplate(
                "\$Type \$No \$Title \$CleanTitle \$Pages \$Size \$Volume \$SeriesName \$LibraryName \$Format \$Created \$ReleaseDate",
                vars(fileSize = 3.0 * 1024 * 1024, pages = 9),
            )

        assertEquals("​Chapter 05 T Clean 9 3.0 MB 2 S Lib CBZ c r".replace("​", ""), out.replace("​", ""))
    }

    @Test
    fun `empty pages and size vanish and unknown variables are removed`() {
        assertEquals("a b", helper.processChapterTemplate("a \$Pages \$Size \$Nope b", vars()))
    }

    @Test
    fun `escaped dollars stay and similar names do not clash`() {
        assertEquals("\$Type Chapter", helper.processChapterTemplate("\\\$Type \$Type", vars(seriesName = "")).plain())
        assertEquals("", helper.processChapterTemplate("\$TypeX", vars(seriesName = "")).plain())
    }

    @Test
    fun `a name that starts with the series name gets an invisible lead`() {
        val out = helper.processChapterTemplate("\$SeriesName 5", vars(seriesName = "Berserk"))

        assertEquals("​Berserk 5", out)
    }

    // --- chapterFromVolume ------------------------------------------------------------------

    private fun name(
        chapter: eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterDto,
        volume: eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto,
        webtoon: Boolean = false,
        library: LibraryTypeEnum? = null,
        title: String = "",
        format: String = "\$CleanTitle",
    ) = helper.chapterFromVolume(chapter, volume, libraryType = library, isWebtoon = webtoon, mangaTitle = title, chapterTitleFormat = format).name.plain()

    @Test
    fun `regular chapters use the cleaned title or a default`() {
        val vol = volumeDto(min = 2.0)
        assertEquals("Boss", name(chapterDto(number = "5", titleName = "Boss"), vol))
        assertEquals("Volume 2 Chapter 05", name(chapterDto(number = "5"), vol))
        assertEquals("Episode 05", name(chapterDto(number = "5"), vol, webtoon = true))
        assertEquals("Chapter 05 Boss", name(chapterDto(number = "5", titleName = "Boss"), vol, format = "\$Type \$No \$Title"))
    }

    @Test
    fun `single file volumes are named after the volume`() {
        val ch = chapterDto(number = "-100000", min = -100000.0)
        assertEquals("Volume 3", name(ch, volumeDto(min = 3.0, chapters = listOf(ch))))
        assertEquals("Season 3", name(ch, volumeDto(min = 3.0, chapters = listOf(ch)), webtoon = true))
        assertEquals("Berserk Deluxe", name(ch, volumeDto(min = 3.0, name = "Berserk Deluxe", chapters = listOf(ch))))
        assertEquals("Volume 4", name(ch, volumeDto(min = 3.0, name = "04", chapters = listOf(ch))))
        assertEquals("Season 4", name(ch, volumeDto(min = 3.0, name = "04", chapters = listOf(ch)), webtoon = true))
    }

    @Test
    fun `specials fall back from title name to title to range`() {
        val vol = volumeDto(min = SPECIAL)

        fun sp(
            titleName: String? = null,
            title: String = "",
            range: String = "",
        ) = name(chapterDto(number = "0", min = SPECIAL, range = range, title = title, titleName = titleName), vol)

        assertEquals("Omake", sp(titleName = "Omake"))
        assertEquals("Special 02", sp(titleName = "2"))
        assertEquals("Extra", sp(title = "Extra"))
        assertEquals("Special 03", sp(title = "3"))
        assertEquals("a.cbz", sp(range = "a.cbz"))
        assertEquals("Special 04", sp(range = "4"))
        assertEquals("Special", sp())
    }

    @Test
    fun `chapters without a volume use the chapter number`() {
        val vol = volumeDto(min = UNNUMBERED_VOLUME)
        assertEquals("Chapter 05", name(chapterDto(number = "5"), vol, library = LibraryTypeEnum.Manga))
        assertEquals("Episode 05", name(chapterDto(number = "5"), vol, library = LibraryTypeEnum.Manga, webtoon = true))
        assertEquals("Boss", name(chapterDto(number = "5", titleName = "Boss"), vol, library = LibraryTypeEnum.Manga))
    }

    @Test
    fun `comic issues are numbered`() {
        val vol = volumeDto(min = UNNUMBERED_VOLUME)

        fun issue(
            number: String = "5",
            titleName: String? = null,
        ) = name(chapterDto(number = number, titleName = titleName), vol, library = LibraryTypeEnum.Comic)

        assertEquals("Issue #005", issue())
        assertEquals("Final Battle", issue(titleName = "Final Battle"))
        assertEquals("Issue #012", issue(titleName = "12"))
        assertEquals("Issue #005", issue(titleName = "###"))
        assertEquals("Issue #1.5", issue(number = "1.5"))
    }

    @Test
    fun `chapter numbers sort volumes before chapters and mark split files`() {
        val reg = helper.chapterFromVolume(chapterDto(number = "5"), volumeDto(min = 2.0))
        val decimal = helper.chapterFromVolume(chapterDto(number = "5.5"), volumeDto(min = 2.0))
        val sfvCh = chapterDto(number = "-100000", min = -100000.0)
        val sfv = helper.chapterFromVolume(sfvCh, volumeDto(min = 3.0, chapters = listOf(sfvCh)), singleFileVolumeNumber = 3.0)
        val special = helper.chapterFromVolume(chapterDto(number = "0", min = SPECIAL), volumeDto(min = SPECIAL))
        val split = helper.chapterFromVolume(chapterDto(id = 9, number = "5", files = listOf(fileDto(), fileDto())), volumeDto(min = 2.0))

        assertEquals("5", reg.number)
        assertEquals("/Chapter/1", reg.url)
        assertEquals("5.5", decimal.number)
        // Volumes and specials carry no chapter number, so trackers leave them alone.
        assertEquals("3", sfv.volume)
        assertNull(sfv.number)
        assertNull(special.number)
        assertNull(special.volume)
        assertEquals("5.002", split.number)
        assertEquals("/Chapter/9?split=2", split.url)
    }

    @Test
    fun `volume decimals are kept for volumes`() {
        val ch = chapterDto(number = "-100000", min = -100000.0)

        val sfv = helper.chapterFromVolume(ch, volumeDto(min = 1.5, chapters = listOf(ch)), singleFileVolumeNumber = 1.5)

        assertEquals("1.5", sfv.volume)
    }

    @Test
    fun `upload date follows the release date setting`() {
        val ch = chapterDto(number = "5", releaseDate = "2021-05-06T07:08:09")
        val vol = volumeDto(min = 2.0)

        val created = helper.chapterFromVolume(ch, vol, useReleaseDate = false)
        val released = helper.chapterFromVolume(ch, vol, useReleaseDate = true)
        val noRelease = helper.chapterFromVolume(chapterDto(number = "5"), vol, useReleaseDate = true)

        assertEquals(helper.parseDateSafe("2020-01-02T03:04:05"), created.date_upload)
        assertEquals(helper.parseDateSafe("2021-05-06T07:08:09"), released.date_upload)
        assertEquals(helper.parseDateSafe("2020-01-02T03:04:05"), noRelease.date_upload)
    }

    @Test
    fun `scanlator follows its template for every type`() {
        fun scan(
            chapter: eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterDto,
            volume: eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto,
            webtoon: Boolean = false,
            library: LibraryTypeEnum? = null,
            sfv: Double? = null,
            format: String = "\$Type|\$No|\$Pages|\$Format|\$Size|\$CleanTitle",
        ) = helper.chapterFromVolume(chapter, volume, sfv, library, webtoon, scanlatorFormat = format, volumePageCount = volume.pages).scanlator.plain()

        val files = listOf(fileDto(bytes = 2 * 1024 * 1024, extension = "cbz"))
        assertEquals("Chapter|05|5|CBZ|2.0 MB|Volume 2 Chapter 05", scan(chapterDto(number = "5", files = files), volumeDto(min = 2.0)))
        assertEquals("Episode|05|5|CBZ|2.0 MB|Boss", scan(chapterDto(number = "5", titleName = "Boss", files = files), volumeDto(min = 2.0), webtoon = true))
        assertEquals("Issue|05", scan(chapterDto(number = "5"), volumeDto(min = UNNUMBERED_VOLUME), library = LibraryTypeEnum.Comic, format = "\$Type|\$No"))
        assertEquals("Special||5", scan(chapterDto(number = "0", min = SPECIAL), volumeDto(min = SPECIAL), format = "\$Type|\$No|\$Pages"))
    }

    @Test
    fun `scanlator clean title covers numeric and named titles`() {
        val vol = volumeDto(min = 2.0)

        fun scan(
            titleName: String?,
            library: LibraryTypeEnum? = null,
            webtoon: Boolean = false,
            volume: eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto = vol,
        ) = helper.chapterFromVolume(
            chapterDto(number = "5", titleName = titleName),
            volume,
            libraryType = library,
            isWebtoon = webtoon,
            chapterTitleFormat = "x",
            scanlatorFormat = "\$CleanTitle",
        ).scanlator.plain()

        assertEquals("Boss", scan("Boss"))
        assertEquals("Chapter 07", scan("7"))
        assertEquals("Episode 07", scan("7", webtoon = true))
        assertEquals("Issue #007", scan("7", library = LibraryTypeEnum.Comic, volume = volumeDto(min = UNNUMBERED_VOLUME)))
        assertEquals("Volume 2 Chapter 05", scan(null))
        assertEquals("Season 2 Episode 05", scan(null, webtoon = true))
        assertEquals("Chapter 05", scan(null, volume = volumeDto(min = 0.0)))
        assertEquals("Episode 05", scan(null, webtoon = true, volume = volumeDto(min = 0.0)))
        assertTrue(scan(null, library = LibraryTypeEnum.Comic, volume = volumeDto(min = UNNUMBERED_VOLUME)).endsWith("005"))
    }

    @Test
    fun `single file volume scanlator uses the whole volume`() {
        val ch = chapterDto(number = "-100000", min = -100000.0, pages = 1, files = listOf(fileDto(bytes = 1024 * 1024)))
        val vol = volumeDto(min = 3.0, pages = 80, chapters = listOf(ch))

        val c = helper.chapterFromVolume(ch, vol, singleFileVolumeNumber = 3.0, scanlatorFormat = "\$Type \$No \$Pages \$Size \$Format", volumePageCount = 80)
        val web = helper.chapterFromVolume(ch, vol, singleFileVolumeNumber = 3.0, isWebtoon = true, scanlatorFormat = "\$Type", volumePageCount = 80)

        assertEquals("Volume 3 80 1.0 MB CBZ", c.scanlator.plain())
        assertEquals("Season", web.scanlator.plain())
    }

    @Test
    fun `the series name comes from the map when the title is blank`() {
        helper.seriesMap.addSeries(series(7, "Mapped", library = "Lib"))
        val ch = chapterDto(number = "5")

        val named = helper.chapterFromVolume(ch, volumeDto(min = 2.0), chapterTitleFormat = "\$SeriesName/\$LibraryName", mangaTitle = "")

        assertEquals("​Mapped/Lib", named.name)
    }

    // --- odd input --------------------------------------------------------------------------

    private val huge = "99999999999" // only digits, but too big for an Int

    @Test
    fun `numbers too big for an int are kept as they are`() {
        val special = volumeDto(min = SPECIAL)

        fun sp(
            titleName: String? = null,
            title: String = "",
            range: String = "",
        ) = name(chapterDto(number = "0", min = SPECIAL, range = range, title = title, titleName = titleName), special)

        assertEquals("Special $huge", sp(titleName = huge))
        assertEquals("Special $huge", sp(title = huge))
        assertEquals("Special $huge", sp(range = huge))

        val sfvCh = chapterDto(number = "-100000", min = -100000.0)
        assertEquals("Volume $huge", name(sfvCh, volumeDto(min = 3.0, name = huge, chapters = listOf(sfvCh))))
        assertEquals("Season $huge", name(sfvCh, volumeDto(min = 3.0, name = huge, chapters = listOf(sfvCh)), webtoon = true))

        val unnumbered = volumeDto(min = UNNUMBERED_VOLUME)
        assertEquals("Issue #$huge", name(chapterDto(number = "5", titleName = huge), unnumbered, library = LibraryTypeEnum.Comic))
        assertEquals("Chapter $huge", scanlatorOf(chapterDto(number = "5", titleName = huge), volumeDto(min = 2.0)))
        assertEquals("Issue #$huge", scanlatorOf(chapterDto(number = "5", titleName = huge), unnumbered, LibraryTypeEnum.Comic))
    }

    private fun scanlatorOf(
        chapter: eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterDto,
        volume: eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto,
        library: LibraryTypeEnum? = null,
    ) = helper.chapterFromVolume(chapter, volume, libraryType = library, chapterTitleFormat = "x", scanlatorFormat = "\$CleanTitle").scanlator.plain()

    @Test
    fun `a bare numbered abbreviation is spelled out`() {
        assertEquals("Chapter 8", clean("Ch. 08"))
        assertEquals("Episode 8", clean("Ch. 08", webtoon = true))
        assertEquals("Episode 5", clean("Ep. 05"))
        assertEquals("Episode 5", clean("Ep. 05", webtoon = true))
        assertEquals("Volume 2", clean("Vol. 02"))
        assertEquals("Season 2", clean("Vol. 02", webtoon = true))
        assertEquals("Season 3", clean("S. 03"))
        assertEquals("Season 3", clean("S. 03", webtoon = true))
    }

    @Test
    fun `the demographic can come from the tags alone`() {
        assertEquals("Seinen", helper.extractDemographicAndFormat(emptyList(), listOf("Seinen")).first)
        assertEquals("josei", helper.extractDemographic(emptyList(), listOf("josei")).first)
    }

    @Test
    fun `size and format come from the files of every kind of chapter`() {
        val files = listOf(fileDto(bytes = 2 * 1024 * 1024, extension = "epub"))

        fun scan(
            chapter: eu.kanade.tachiyomi.extension.all.kavita.dto.ChapterDto,
            volume: eu.kanade.tachiyomi.extension.all.kavita.dto.VolumeDto,
            library: LibraryTypeEnum? = null,
            sfv: Double? = null,
        ) = helper.chapterFromVolume(chapter, volume, sfv, library, scanlatorFormat = "\$Size|\$Format|\$Pages", volumePageCount = volume.pages).scanlator.plain()

        val sfvChapter = chapterDto(number = "-100000", min = -100000.0, files = files)

        assertEquals("2.0 MB|EPUB|5", scan(chapterDto(number = "0", min = SPECIAL, files = files), volumeDto(min = SPECIAL)))
        assertEquals("2.0 MB|EPUB|5", scan(chapterDto(number = "5", files = files), volumeDto(min = UNNUMBERED_VOLUME), LibraryTypeEnum.Comic))
        assertEquals("2.0 MB|EPUB|5", scan(sfvChapter, volumeDto(min = 3.0, chapters = listOf(sfvChapter)), sfv = 3.0))
        assertEquals("||5", scan(chapterDto(number = "5"), volumeDto(min = UNNUMBERED_VOLUME), LibraryTypeEnum.Comic))
    }
}
