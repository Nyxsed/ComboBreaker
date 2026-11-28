package ru.nyxsed.combobreaker.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.domain.matchup.SideboardValidation
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.PlayOrder

@StringRes
fun PlayOrder.labelRes(): Int = when (this) {
    PlayOrder.ON_THE_PLAY -> R.string.play_order_on_the_play
    PlayOrder.ON_THE_DRAW -> R.string.play_order_on_the_draw
}

/** The IN and OUT totals of each play order, one line per order. */
@Composable
fun playOrderCounts(validation: SideboardValidation): String =
    playOrderCounts(validation::totalIn, validation::totalOut)

@Composable
fun playOrderCounts(plan: MatchupPlan): String = playOrderCounts(plan::totalIn, plan::totalOut)

@Composable
private fun playOrderCounts(totalIn: (PlayOrder) -> Int, totalOut: (PlayOrder) -> Int): String {
    val lines = mutableListOf<String>()
    for (order in PlayOrder.entries) {
        lines += stringResource(
            R.string.play_order_counts,
            stringResource(order.labelRes()),
            totalIn(order),
            totalOut(order),
        )
    }
    return lines.joinToString("\n")
}
