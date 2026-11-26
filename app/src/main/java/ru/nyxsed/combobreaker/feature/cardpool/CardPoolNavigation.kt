package ru.nyxsed.combobreaker.feature.cardpool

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
data object CardPoolRoute

fun NavGraphBuilder.cardPoolScreen() {
    composable<CardPoolRoute> { CardPoolScreen() }
}

/** Placeholder: the card pool is implemented in a later stage. */
@Composable
fun CardPoolScreen() {
    ScreenScaffold(title = stringResource(R.string.card_pool_title)) { padding ->
        FeatureStub(
            description = stringResource(R.string.card_pool_stub),
            modifier = Modifier.padding(padding),
        )
    }
}
