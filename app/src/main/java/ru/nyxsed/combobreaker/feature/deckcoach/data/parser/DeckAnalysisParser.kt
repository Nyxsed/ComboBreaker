package ru.nyxsed.combobreaker.feature.deckcoach.data.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import ru.nyxsed.combobreaker.feature.deckcoach.domain.model.RequestedSideboards
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.SourceDto
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import javax.inject.Inject

/** Reads the answer of a deck analysis the same way as every other answer of an AI. */
class DeckAnalysisParser @Inject constructor(
    private val parser: AiResponseParser,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** @param sideboards what the request asked for: the answer must have exactly those parts. */
    fun parse(response: String, sideboards: RequestedSideboards): ParseResult<DeckAnalysisDto> =
        parser.parse(response, DeckAnalysisSchema.of(sideboards), marker = "goodHands") {
            json.decodeFromJsonElement<DeckAnalysisDto>(it)
        }
}

/** The sources an answer states; whether they may be shown is decided by the source policy. */
fun SourceDto.toSource() = ResearchSource(
    title = title.trim(),
    url = url.trim(),
    publishedAt = publishedAt?.trim()?.ifEmpty { null },
    accessedAt = accessedAt?.trim()?.ifEmpty { null },
    description = description?.trim()?.ifEmpty { null },
)
