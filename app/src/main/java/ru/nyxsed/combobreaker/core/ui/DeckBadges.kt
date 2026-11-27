package ru.nyxsed.combobreaker.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.component.BadgeStyle
import ru.nyxsed.combobreaker.core.designsystem.component.StatusBadge
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.ui.mana.ManaCost

object DeckBadgeTestTags {
    const val COLOR_IDENTITY = "color_identity"
}

@Composable
fun FormatBadge(format: DeckFormat, modifier: Modifier = Modifier) {
    StatusBadge(stringResource(format.labelRes()), modifier, style = BadgeStyle.NEUTRAL)
}

/**
 * The color identity of a deck with the game's own symbols, in the usual order; the colorless
 * symbol for a deck without colors.
 *
 * @param colors `null` when unknown: then nothing is shown.
 */
@Composable
fun ColorIdentityIndicator(colors: Set<MtgColor>?, modifier: Modifier = Modifier, symbolSize: TextUnit = 16.sp) {
    if (colors == null) return
    val ordered = MtgColor.entries.filter { it in colors }
    val notation = if (ordered.isEmpty()) "{C}" else ordered.joinToString("") { "{${it.symbol}}" }
    val names = ordered.map { stringResource(it.nameRes()) }.joinToString(", ")
        .ifEmpty { stringResource(R.string.color_colorless) }
    val description = stringResource(R.string.color_identity_description, names)
    ManaCost(
        notation,
        modifier
            .testTag(DeckBadgeTestTags.COLOR_IDENTITY)
            .clearAndSetSemantics { contentDescription = description },
        symbolSize = symbolSize,
    )
}

private fun MtgColor.nameRes(): Int = when (this) {
    MtgColor.WHITE -> R.string.color_white
    MtgColor.BLUE -> R.string.color_blue
    MtgColor.BLACK -> R.string.color_black
    MtgColor.RED -> R.string.color_red
    MtgColor.GREEN -> R.string.color_green
}
