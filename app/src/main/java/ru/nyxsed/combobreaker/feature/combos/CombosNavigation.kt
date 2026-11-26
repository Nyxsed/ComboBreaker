package ru.nyxsed.combobreaker.feature.combos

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
data object CombosRoute

fun NavGraphBuilder.combosScreen() {
    composable<CombosRoute> { CombosScreen() }
}

/** Placeholder: combo search is implemented in a later stage. */
@Composable
fun CombosScreen() {
    ScreenScaffold(title = stringResource(R.string.combos_title)) { padding ->
        FeatureStub(
            description = stringResource(R.string.combos_stub),
            modifier = Modifier.padding(padding),
        )
    }
}
