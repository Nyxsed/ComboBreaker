package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import ru.nyxsed.combobreaker.core.designsystem.theme.Spacing

/** Header of a group inside a list ("Main deck", "Matchups", ...). */
@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(horizontal = Spacing.m, vertical = Spacing.s)
            .semantics { heading() },
    )
}
