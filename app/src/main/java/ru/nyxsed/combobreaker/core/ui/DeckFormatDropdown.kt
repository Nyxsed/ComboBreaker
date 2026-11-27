package ru.nyxsed.combobreaker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedDropdown
import ru.nyxsed.combobreaker.core.model.DeckFormat

/** Read-only dropdown for choosing a [DeckFormat]. */
@Composable
fun DeckFormatDropdown(
    format: DeckFormat,
    onFormatChange: (DeckFormat) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    ThemedDropdown(
        selected = format,
        options = DeckFormat.entries,
        label = stringResource(R.string.field_format),
        optionLabel = { stringResource(it.labelRes()) },
        onSelected = onFormatChange,
        modifier = modifier,
        enabled = enabled,
    )
}
