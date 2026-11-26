package ru.nyxsed.combobreaker.feature.playmode

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.FeatureStub
import ru.nyxsed.combobreaker.core.designsystem.component.ScreenScaffold

@Serializable
data object PlayModeRoute

fun NavGraphBuilder.playModeScreen() {
    composable<PlayModeRoute> { PlayModeScreen() }
}

/** Placeholder: play mode is implemented in a later stage. */
@Composable
fun PlayModeScreen() {
    ScreenScaffold(title = stringResource(R.string.play_mode_title)) { padding ->
        FeatureStub(
            description = stringResource(R.string.play_mode_stub),
            modifier = Modifier.padding(padding),
        )
    }
}
