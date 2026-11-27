package ru.nyxsed.combobreaker.feature.sideboardassistant.presentation.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.SectionHeader
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.ui.mana.ManaText
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.ResearchSource
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.model.SourceOrigin

/** A colored note: [isError] for what blocks saving, otherwise something to be aware of. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    val container: Color
    val content: Color
    if (isError) {
        container = MaterialTheme.colorScheme.errorContainer
        content = MaterialTheme.colorScheme.onErrorContainer
    } else {
        container = MaterialTheme.colorScheme.tertiaryContainer
        content = MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(color = container, contentColor = content, shape = MaterialTheme.shapes.small, modifier = modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(Spacing.s))
    }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choice(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelected: (T) -> Unit,
    testTag: (T) -> String,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(
        modifier
            .fillMaxWidth()
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelected(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                modifier = Modifier.testTag(testTag(option)),
            ) { Text(label(option)) }
        }
    }
}

/** A labelled row of a form. */
@Composable
fun FieldLabel(text: String) {
    Row(Modifier.padding(top = Spacing.xs)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

fun Context.copyToClipboard(label: String, text: String) {
    getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
}

/** The text on the clipboard, if any; read only when the user asks to paste. */
fun Context.clipboardText(): String? =
    getSystemService(ClipboardManager::class.java).primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(this)
        ?.toString()
        ?.takeIf { it.isNotBlank() }
