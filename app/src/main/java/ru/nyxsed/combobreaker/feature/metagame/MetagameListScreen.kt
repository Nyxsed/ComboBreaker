package ru.nyxsed.combobreaker.feature.metagame

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold
import ru.nyxsed.combobreaker.core.designsystem.component.SecondaryButton
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.ui.UiStateContent
import ru.nyxsed.combobreaker.core.ui.labelRes

object MetagameListTestTags {
    const val OTHER_FORMAT = "metagame_other_format"
    fun format(format: DeckFormat) = "metagame_format_$format"
}

@Composable
fun MetagameListScreen(
    onNavigateBack: () -> Unit,
    onOpenFormat: (DeckFormat) -> Unit,
    viewModel: MetagameListViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ScreenScaffold(title = stringResource(R.string.metagame_title), onNavigateBack = onNavigateBack) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        UiStateContent(state = state, modifier = modifier, onRetry = viewModel::onRetry) { list ->
            LazyColumn(modifier) {
                item(key = "hint") {
                    Text(
                        stringResource(R.string.metagame_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(Spacing.m),
                    )
                }
                items(list.rows, key = { it.format.name }) { row ->
                    FormatRow(row) { onOpenFormat(row.format) }
                    HorizontalDivider()
                }
                if (list.otherFormats.isNotEmpty()) {
                    item(key = "other") { OtherFormats(list.otherFormats, onOpenFormat) }
                }
            }
        }
    }
}

@Composable
private fun FormatRow(row: MetagameRow, onClick: () -> Unit) {
    val context = LocalContext.current
    ListItem(
        modifier = Modifier
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(MetagameListTestTags.format(row.format)),
        headlineContent = { Text(stringResource(row.format.labelRes())) },
        supportingContent = {
            val metagame = row.metagame
            if (metagame == null) {
                Text(stringResource(R.string.metagame_empty))
            } else {
                Text(metagame.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        },
        overlineContent = row.metagame?.let { metagame ->
            {
                val date = DateUtils.formatDateTime(
                    context,
                    metagame.updatedAt.toEpochMilli(),
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR,
                )
                Text(stringResource(R.string.metagame_updated, date))
            }
        },
    )
}

/** Formats without decks and without a metagame, hidden behind a button to keep the list short. */
@Composable
private fun OtherFormats(formats: List<DeckFormat>, onOpenFormat: (DeckFormat) -> Unit) {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Box(Modifier.padding(Spacing.m)) {
        SecondaryButton(
            onClick = { isOpen = true },
            modifier = Modifier
                .fillMaxWidth()
                .testTag(MetagameListTestTags.OTHER_FORMAT),
        ) { Text(stringResource(R.string.metagame_other_format)) }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            formats.forEach { format ->
                DropdownMenuItem(
                    text = { Text(stringResource(format.labelRes())) },
                    onClick = {
                        isOpen = false
                        onOpenFormat(format)
                    },
                )
            }
        }
    }
}
