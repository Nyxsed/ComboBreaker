package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

/**
 * A note across the page: [isError] for what is wrong, otherwise something to be aware of. The
 * two differ by their icon and its spoken name, not only by color.
 */
@Composable
fun NoticeBanner(text: String, modifier: Modifier = Modifier, isError: Boolean = false) {
    val tokens = MaterialTheme.tokens
    Surface(
        color = if (isError) tokens.colors.errorContainer else tokens.colors.warningContainer,
        contentColor = if (isError) tokens.colors.onErrorContainer else tokens.colors.onWarningContainer,
        shape = tokens.shapes.chip,
        border = BorderStroke(
            tokens.shapes.borderWidth,
            if (isError) tokens.colors.error else tokens.colors.warning,
        ),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(Spacing.s), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Icon(
                if (isError) Icons.Filled.Warning else Icons.Filled.Info,
                contentDescription = stringResource(if (isError) R.string.notice_error else R.string.notice_info),
                modifier = Modifier.size(20.dp),
            )
            Text(text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
