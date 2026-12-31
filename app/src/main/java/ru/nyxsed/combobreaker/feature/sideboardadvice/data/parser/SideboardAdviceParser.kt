package ru.nyxsed.combobreaker.feature.sideboardadvice.data.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.AiResponseParser
import ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser.ParseResult
import javax.inject.Inject

/** Reads the answer of a sideboard advice request the same way as every other answer of an AI. */
class SideboardAdviceParser @Inject constructor(
    private val parser: AiResponseParser,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(response: String): ParseResult<SideboardAdviceDto> =
        parser.parse(response, SideboardAdviceSchema.json, marker = "replacements") {
            json.decodeFromJsonElement<SideboardAdviceDto>(it)
        }
}
