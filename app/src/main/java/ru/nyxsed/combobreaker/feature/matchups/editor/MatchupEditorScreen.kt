package ru.nyxsed.combobreaker.feature.matchups.editor

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.FeatureStub
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold

/** Placeholder: the matchup editor is implemented in a later stage. */
@Composable
fun MatchupEditorScreen(
    isNewMatchup: Boolean,
    onNavigateBack: () -> Unit,
) {
    val title = stringResource(
        if (isNewMatchup) R.string.matchup_editor_title_new else R.string.matchup_editor_title_edit,
    )
    ScreenScaffold(title = title, onNavigateBack = onNavigateBack) { padding ->
        FeatureStub(
            description = stringResource(R.string.matchup_editor_stub),
            modifier = Modifier.padding(padding),
        )
    }
}
