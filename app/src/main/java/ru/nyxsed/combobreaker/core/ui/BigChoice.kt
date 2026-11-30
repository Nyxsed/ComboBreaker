package ru.nyxsed.combobreaker.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.core.designsystem.component.ContentCard
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing

/** A large, easy to hit option with big text. */
@Composable
fun BigChoice(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    warning: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    titleMaxLines: Int = Int.MAX_VALUE,
) {
    ContentCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .heightIn(min = 72.dp)
                .padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                Box(Modifier.padding(end = Spacing.m)) { leading() }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = titleMaxLines,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(subtitle, style = MaterialTheme.typography.bodyMedium)
                warning?.invoke()
            }
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
        }
    }
}
