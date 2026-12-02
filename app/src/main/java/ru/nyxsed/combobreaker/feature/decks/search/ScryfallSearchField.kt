package ru.nyxsed.combobreaker.feature.decks.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedIconButton
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedTextField
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing

const val SCRYFALL_SYNTAX_URL = "https://scryfall.com/docs/syntax"

/** The field of a card search in Scryfall's syntax, with the link to the description of it below. */
@Composable
fun ScryfallSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    fieldModifier: Modifier = Modifier,
    /** An icon of the screen at the end of the field, after the cross. */
    extraIcon: @Composable () -> Unit = {},
) {
    val uriHandler = LocalUriHandler.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        ThemedTextField(
            value = query,
            onValueChange = onQueryChange,
            label = { Text(stringResource(R.string.editor_search_label)) },
            placeholder = { Text(stringResource(R.string.editor_search_placeholder)) },
            singleLine = true,
            trailingIcon = {
                Row {
                    if (query.isNotEmpty()) {
                        ThemedIconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Filled.Clear, contentDescription = stringResource(R.string.action_clear))
                        }
                    }
                    extraIcon()
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = fieldModifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.search_syntax_link),
            style = MaterialTheme.typography.bodySmall.copy(textDecoration = TextDecoration.Underline),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.clickable { runCatching { uriHandler.openUri(SCRYFALL_SYNTAX_URL) } },
        )
    }
}
