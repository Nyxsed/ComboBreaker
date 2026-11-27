package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.InfoCard
import ru.nyxsed.combobreaker.core.designsystem.component.TertiaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMError
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.LLMModel
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.OutputMode
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.repository.Support
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.ApiTarget
import ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.viewmodel.GenerationFailure
import java.util.Locale

object ApiTestTags {
    const val TARGET = "ai_api_target"
    const val OPEN_SETTINGS = "ai_open_settings"
}

/** Where a request would go: the user sees the service and the model before sending. */
@Composable
fun ApiTargetCard(target: ApiTarget, onOpenSettings: () -> Unit, modifier: Modifier = Modifier) {
    InfoCard(
        modifier
            .fillMaxWidth()
            .testTag(ApiTestTags.TARGET),
    ) {
        Column(Modifier.padding(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            ApiTargetLines(target)
            target.problem?.let { Notice(llmErrorText(it), isError = true) }
            if (target.isReady) {
                Text(stringResource(R.string.ai_cost_warning), style = MaterialTheme.typography.bodySmall)
            }
            TertiaryButton(onClick = onOpenSettings, modifier = Modifier.testTag(ApiTestTags.OPEN_SETTINGS)) {
                Text(stringResource(R.string.ai_settings_title))
            }
        }
    }
}

@Composable
fun ApiTargetLines(target: ApiTarget) {
    val provider = target.provider ?: return
    Text(
        stringResource(R.string.ai_api_provider, provider.displayName()),
        style = MaterialTheme.typography.titleSmall,
    )
    val model = target.model ?: return
    Text(stringResource(R.string.ai_api_model, model.id), style = MaterialTheme.typography.titleSmall)
    modelPrice(model)?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
    Text(
        stringResource(
            when (target.outputMode) {
                OutputMode.JSON_SCHEMA -> R.string.ai_api_output_schema
                OutputMode.JSON -> R.string.ai_api_output_json
                OutputMode.TEXT -> R.string.ai_api_output_text
            },
        ),
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
fun modelCapabilities(model: LLMModel): String {
    @Composable
    fun support(value: Support) = stringResource(
        when (value) {
            Support.YES -> R.string.ai_support_yes
            Support.NO -> R.string.ai_support_no
            Support.UNKNOWN -> R.string.ai_support_unknown
        },
    )
    val lines = mutableListOf(
        stringResource(R.string.ai_capability_schema, support(model.structuredOutput)),
        stringResource(R.string.ai_capability_web, support(model.webSearch)),
    )
    model.contextLength?.let { lines += stringResource(R.string.ai_capability_context, it) }
    return lines.joinToString(" · ")
}

/**
 * The list price, if the service publishes one. A zero price is not called free: the web search
 * is billed separately and offers change.
 */
@Composable
fun modelPrice(model: LLMModel): String? {
    val input = model.inputPricePerMillion ?: return null
    val output = model.outputPricePerMillion ?: return null
    fun format(value: Double) = String.format(Locale.US, "%.2f", value)
    return stringResource(R.string.ai_model_price, format(input), format(output))
}

@Composable
fun llmErrorText(error: LLMError): String {
    val text = when (error) {
        LLMError.ApiDisabled -> stringResource(R.string.ai_llm_disabled)
        LLMError.NoProvider -> stringResource(R.string.ai_llm_no_provider)
        LLMError.MissingKey -> stringResource(R.string.ai_llm_missing_key)
        LLMError.NoModel -> stringResource(R.string.ai_llm_no_model)
        is LLMError.InvalidRequest -> stringResource(R.string.ai_llm_invalid_request)
        is LLMError.Unauthorized -> stringResource(R.string.ai_llm_unauthorized)
        is LLMError.PaymentRequired -> stringResource(R.string.ai_llm_payment)
        is LLMError.Forbidden -> stringResource(R.string.ai_llm_forbidden)
        is LLMError.RateLimited -> error.retryAfterSeconds
            ?.let { stringResource(R.string.ai_llm_rate_limited_wait, it.toInt()) }
            ?: stringResource(R.string.ai_llm_rate_limited)
        is LLMError.ModelUnavailable -> stringResource(R.string.ai_llm_model_unavailable)
        is LLMError.ContextTooLong -> stringResource(R.string.ai_llm_context)
        is LLMError.UnsupportedStructuredOutput -> stringResource(R.string.ai_llm_no_structured_output)
        is LLMError.Server -> stringResource(R.string.ai_llm_server, error.httpCode)
        LLMError.Timeout -> stringResource(R.string.ai_llm_timeout)
        LLMError.NoNetwork -> stringResource(R.string.ai_llm_no_network)
        is LLMError.Blocked -> stringResource(R.string.ai_llm_blocked, error.reason)
        LLMError.Truncated -> stringResource(R.string.ai_llm_truncated)
        is LLMError.InvalidResponse -> stringResource(R.string.ai_llm_invalid_response)
    }
    val detail = when (error) {
        is LLMError.InvalidRequest -> error.detail
        is LLMError.Unauthorized -> error.detail
        is LLMError.PaymentRequired -> error.detail
        is LLMError.Forbidden -> error.detail
        is LLMError.RateLimited -> error.detail
        is LLMError.ModelUnavailable -> error.detail
        is LLMError.ContextTooLong -> error.detail
        is LLMError.UnsupportedStructuredOutput -> error.detail
        is LLMError.InvalidResponse -> error.detail
        else -> ""
    }
    return if (detail.isBlank()) text else text + "\n" + stringResource(R.string.ai_llm_service_says, detail)
}

@Composable
fun generationFailureText(failure: GenerationFailure): String = when (failure) {
    is GenerationFailure.Api -> llmErrorText(failure.error)
    is GenerationFailure.Unreadable -> parseErrorText(failure.error)
    is GenerationFailure.Rejected -> failure.errors.map { planErrorText(it) }.joinToString("\n")
}
