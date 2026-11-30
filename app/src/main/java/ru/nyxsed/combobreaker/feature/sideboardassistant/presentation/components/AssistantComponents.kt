package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.NoticeBanner
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedCheckbox
import ru.nyxsed.combobreaker.core.designsystem.component.ThemedSegmentedControl
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin

/** A note of the assistant: [isError] for what blocks saving, otherwise something to be aware of. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    NoticeBanner(text, modifier, isError)
}

/** A titled list of sentences; nothing if the list is empty. Symbols such as {G} are drawn. */
@Composable
fun BulletSection(title: String, lines: List<String>) {
    if (lines.isEmpty()) return
    SectionHeader(title)
    Column(Modifier.padding(horizontal = Spacing.m)) {
        lines.forEach { ManaText("• $it", style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Web sources with their dates, and where they come from. */
@Composable
fun SourceList(sources: List<ResearchSource>, origin: SourceOrigin, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            stringResource(origin.labelRes()),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val uriHandler = LocalUriHandler.current
        sources.forEach { source ->
            Column(Modifier.padding(vertical = Spacing.xs)) {
                Text(
                    source.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .clickable { runCatching { uriHandler.openUri(source.url) } }
                        .testTag("ai_source"),
                )
                Text(source.url, style = MaterialTheme.typography.bodySmall)
                val published = source.publishedAt?.let { stringResource(R.string.ai_source_published, it) }
                    ?: stringResource(R.string.ai_source_no_date)
                val accessed = source.accessedAt?.let { stringResource(R.string.ai_source_accessed, it) }
                Text(
                    listOfNotNull(published, accessed).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                source.description?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
fun <T> Choice(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelected: (T) -> Unit,
    testTag: (T) -> String,
    modifier: Modifier = Modifier,
) {
    ThemedSegmentedControl(options, selected, label, onSelected, modifier, testTag = testTag)
}

/** A labelled row of a form. */
const val LOCAL_META_CHOICE_TAG = "ai_use_local_meta"

/** Whether a request carries the saved local metagame of the deck's format. */
@Composable
fun LocalMetaChoice(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .testTag(LOCAL_META_CHOICE_TAG),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThemedCheckbox(checked = checked, onCheckedChange = null)
        Text(stringResource(R.string.ai_use_local_meta), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun FieldLabel(text: String) {
    Row(Modifier.padding(top = Spacing.xs)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}
