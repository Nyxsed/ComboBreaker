package ru.nyxsed.combobreaker.core.ui.mana

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nyxsed.combobreaker.core.domain.symbol.ManaSegment

/**
 * A mana cost (or any sequence of symbols such as a color identity) as a compact row of equally
 * sized symbols, in the order written. Other text between them, like the `//` of a two-part card,
 * is kept. It uses the same symbols as [ManaText].
 *
 * @param cost notations, e.g. `{2}{W/U}{G/P}`.
 * @param symbolSize in `sp`, so that it follows the user's font size.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManaCost(
    cost: String,
    modifier: Modifier = Modifier,
    symbolSize: TextUnit = 20.sp,
) {
    val segments = remember(cost) { UiManaSymbolParser.parse(cost) }
    val size = with(LocalDensity.current) { symbolSize.toDp() }
    val contentColor = LocalContentColor.current
    FlowRow(
        // Read and found as one cost, by its notation.
        modifier = modifier.clearAndSetSemantics { contentDescription = cost },
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        segments.forEach { segment ->
            when (segment) {
                is ManaSegment.Symbol -> ManaSymbolIcon(segment.symbol, Modifier.size(size), contentColor)
                // Looked up like in a text; shown as written if there is no picture.
                is ManaSegment.Unknown -> ManaText(segment.source, style = TextStyle(fontSize = symbolSize))
                is ManaSegment.Text -> if (segment.source.isNotBlank()) {
                    Text(segment.source.trim(), fontSize = symbolSize * TEXT_SCALE)
                }
            }
        }
    }
}

private const val TEXT_SCALE = 0.8f
