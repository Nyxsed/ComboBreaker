package ru.nyxsed.combobreaker.feature.sideboardassistant.data.provider

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource

/*
 * Pages of DeepSeek's web search, which both of its formats report in much the same way.
 */

private const val MAX_SNIPPET = 160

/** A deep search may return pages by the dozen. */
private const val MAX_UNCITED_SOURCES = 20

private val TIMESTAMP = Regex("""\d{4}-\d{2}-\d{2}T.*""")

internal fun JsonElement?.int(): Int? = (this as? JsonPrimitive)?.intOrNull

/** A found or opened [page]; [dateField] is what the format calls its publication time. */
internal fun deepSeekSource(page: JsonElement?, dateField: String): ResearchSource? {
    val url = page.child("url").string() ?: return null
    val date = page.child(dateField).string()?.takeIf { it.isNotBlank() }
    return ResearchSource(
        title = page.child("title").string()?.takeIf { it.isNotBlank() } ?: url,
        url = url,
        // Of a timestamp the day is enough; anything else is kept as stated.
        publishedAt = if (date != null && TIMESTAMP.matches(date)) date.substringBefore('T') else date,
        description = page.child("snippet").string()?.trim()?.take(MAX_SNIPPET)?.ifEmpty { null },
    )
}

/** A [citation] with `url` and `title`, completed by what is [known] about the same page. */
internal fun deepSeekCitation(citation: JsonElement?, known: Map<String, ResearchSource>): ResearchSource? {
    val url = citation.child("url").string() ?: return null
    // An unknown title may come as the address itself.
    val title = citation.child("title").string()?.takeIf { it.isNotBlank() && it != url }
    val page = known[url]
    return ResearchSource(
        title = title ?: page?.title ?: url,
        url = url,
        publishedAt = page?.publishedAt,
        description = page?.description,
    )
}

/** The [cited] pages; a JSON answer may cite nothing, then the first of the [seen] ones. */
internal fun deepSeekSources(cited: List<ResearchSource>, seen: List<ResearchSource>): List<ResearchSource> =
    cited.distinctBy { it.url }.ifEmpty { seen.distinctBy { it.url }.take(MAX_UNCITED_SOURCES) }
