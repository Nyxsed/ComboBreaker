package ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model

import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support

/**
 * Which DeepSeek models can search the web, and how. The model list does not tell, so this follows
 * the docs as of [ModelTariffs.DEEPSEEK_CHECKED]: `deepseek_web_search` of `chat/completions` is
 * for `deepseek-flash` (https://api-docs.deepseek.com/guides/web_tools/); for `deepseek-v4-pro`
 * the app takes the `web_search` tool of the Anthropic API
 * (https://api-docs.deepseek.com/guides/anthropic_api/).
 */
object DeepSeekWebSearch {
    private const val PRO = "deepseek-v4-pro"

    private val SUPPORT = mapOf(
        "deepseek-flash" to Support.YES,
        // Retired names that are still accepted and served by Flash.
        "deepseek-v4-flash" to Support.YES,
        "deepseek-v4-flash-vision-exp" to Support.YES,
        PRO to Support.YES,
    )

    fun support(modelId: String): Support = SUPPORT[modelId] ?: Support.UNKNOWN

    fun usesMessagesApi(modelId: String): Boolean = modelId == PRO
}
