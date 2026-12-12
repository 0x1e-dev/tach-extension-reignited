package eu.kanade.tachiyomi.extension.all.kavita

import eu.kanade.tachiyomi.source.model.SManga
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import kotlin.math.roundToInt

/** Kavita's AgeRating enum onto the four steps apps know; unrated stays unknown. */
internal fun contentRating(ageRating: Int?): SManga.ContentRating? =
    when (ageRating) {
        in 2..7 -> SManga.ContentRating.Everyone
        8 -> SManga.ContentRating.Teen
        in 9..11 -> SManga.ContentRating.Mature
        in 12..14 -> SManga.ContentRating.Adults
        else -> null
    }

/** Kavita scores run 0 to 100, with 0 meaning there is none. */
internal fun rating(score: Float): SManga.Rating? = score.roundToInt().takeIf { it in 1..100 }?.let { SManga.Rating(it) }

internal fun altTitles(
    title: String,
    vararg others: String?,
): List<String> =
    others
        .mapNotNull { it?.trim() }
        .filter { it.isNotEmpty() && !it.equals(title, ignoreCase = true) }
        .distinct()

/** `WebLinks` is a comma separated list; only http(s) ones are passed on. */
internal fun externalLinks(webLinks: String?): List<SManga.ExternalLink> =
    webLinks
        .orEmpty()
        .split(",")
        .map { it.trim() }
        .distinct()
        .mapNotNull { link ->
            val host = link.toHttpUrlOrNull()?.host ?: return@mapNotNull null
            SManga.ExternalLink(host.removePrefix("www."), link)
        }

/** Ids Kavita has matched itself win over ids read from the web links. */
internal fun trackerIds(
    webLinks: String?,
    aniListId: Int,
    malId: Long,
    mangaBakaId: Int,
): Map<SManga.Tracker, String> {
    val ids = mutableMapOf<SManga.Tracker, String>()
    externalLinks(webLinks).forEach { link ->
        val segments = link.url.toHttpUrlOrNull()?.pathSegments ?: return@forEach
        val id = segments.getOrNull(1)?.takeIf { segments[0] == "manga" && it.toLongOrNull() != null }
        when {
            link.label == "anilist.co" -> {
                id?.let { ids[SManga.Tracker.AniList] = it }
            }

            link.label == "myanimelist.net" -> {
                id?.let { ids[SManga.Tracker.MyAnimeList] = it }
            }

            link.label.startsWith("mangabaka.") -> {
                segments[0].toLongOrNull()?.let { ids[SManga.Tracker.MangaBaka] = it.toString() }
            }

            // The id in the address is the API id written in base 36
            link.label == "mangaupdates.com" && segments[0] == "series" -> {
                segments.getOrNull(1)?.toLongOrNull(36)?.let { ids[SManga.Tracker.MangaUpdates] = it.toString() }
            }
        }
    }
    if (aniListId > 0) ids[SManga.Tracker.AniList] = aniListId.toString()
    if (malId > 0) ids[SManga.Tracker.MyAnimeList] = malId.toString()
    if (mangaBakaId > 0) ids[SManga.Tracker.MangaBaka] = mangaBakaId.toString()
    return ids
}
