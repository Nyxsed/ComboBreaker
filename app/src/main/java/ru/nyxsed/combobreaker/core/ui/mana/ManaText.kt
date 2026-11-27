package ru.nyxsed.combobreaker.core.ui.mana

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbol
import ru.nyxsed.combobreaker.core.domain.symbol.ExtraSymbolSource
import ru.nyxsed.combobreaker.core.domain.symbol.ManaSegment
import ru.nyxsed.combobreaker.core.domain.symbol.ManaSymbol
import ru.nyxsed.combobreaker.core.domain.symbol.ManaSymbolParser

/**
 * Pictures for notations the font does not know, provided once at the root. Without it (previews)
 * such notations stay as written.
 */
val LocalExtraSymbolSource = staticCompositionLocalOf<ExtraSymbolSource> {
    object : ExtraSymbolSource {
        override suspend fun load(key: String): ExtraSymbol? = null
        override suspend fun discard(key: String) = Unit
    }
}

/** One parser, and so one symbol table, for the whole UI. */
internal val UiManaSymbolParser = ManaSymbolParser()

object ManaTestTags {
    /** A picture of a symbol the font does not have. */
    fun extra(notation: String) = "mana_extra_$notation"
}

/** Size of a circle and of its place in a line, in ems of the surrounding text. */
private const val CIRCLE_EM = 1.02f
private const val CIRCLE_PLACE_EM = 1.1f

/**
 * Text with game symbols: `{G}`, `{T}`, `{W/U}`... are shown as symbols, everything else as it is.
 * It behaves like [Text]: the size, color, weight, alignment and line height are those of the
 * text, and symbols scale with it. Copied or read aloud, it gives the original notations.
 *
 * A notation without any symbol stays as written.
 *
 * Not for card names and other texts where braces mean something else.
 *
 * @param symbolScale size of the symbols relative to the usual one.
 */
@Composable
fun ManaText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    symbolScale: Float = 1f,
) {
    val segments = remember(text) { UiManaSymbolParser.parse(text) }
    val extras = rememberExtraSymbols(segments)
    val annotated = remember(segments, extras.loaded.toMap(), symbolScale) {
        annotate(segments, extras.loaded.keys, symbolScale)
    }
    val plainColor = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    // Plain symbols are characters of the font, unreadable for accessibility services.
    val hasFontCharacters = segments.any { it is ManaSegment.Symbol && it.symbol is ManaSymbol.Plain }

    Text(
        text = annotated,
        modifier = if (hasFontCharacters) modifier.semantics { contentDescription = text } else modifier,
        style = style,
        color = plainColor,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        inlineContent = inlineContent(segments, extras, symbolScale),
    )
}

private fun annotate(segments: List<ManaSegment>, loadedExtras: Set<String>, symbolScale: Float): AnnotatedString =
    buildAnnotatedString {
        segments.forEach { segment ->
            when (segment) {
                is ManaSegment.Text -> append(segment.source)
                is ManaSegment.Symbol -> when (val symbol = segment.symbol) {
                    // A symbol without a circle is simply a letter of the Mana font.
                    is ManaSymbol.Plain -> withStyle(
                        SpanStyle(fontFamily = ManaFontFamily, fontSize = symbolScale.em),
                    ) { append(symbol.glyph) }
                    else -> appendInlineContent(segment.source, alternateText = segment.source)
                }
                is ManaSegment.Unknown -> if (segment.lookupKey in loadedExtras) {
                    appendInlineContent(segment.source, alternateText = segment.source)
                } else {
                    append(segment.source)
                }
            }
        }
    }

private fun inlineContent(
    segments: List<ManaSegment>,
    extras: ExtraSymbols,
    symbolScale: Float,
): Map<String, InlineTextContent> {
    val place = Placeholder(
        width = (CIRCLE_PLACE_EM * symbolScale).em,
        height = (CIRCLE_EM * symbolScale).em,
        placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
    )
    return segments.mapNotNull { segment ->
        when (segment) {
            is ManaSegment.Text -> null
            is ManaSegment.Symbol -> segment.source to InlineTextContent(place) {
                ManaSymbolIcon(
                    segment.symbol,
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 0.5.dp),
                )
            }
            is ManaSegment.Unknown -> extras.loaded[segment.lookupKey]?.let { extra ->
                segment.source to InlineTextContent(place) {
                    ExtraSymbolPicture(segment.source, extra, onBroken = { extras.discard(segment.lookupKey!!) })
                }
            }
        }
    }.toMap()
}

@Composable
private fun ExtraSymbolPicture(notation: String, extra: ExtraSymbol, onBroken: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .testTag(ManaTestTags.extra(notation)),
        contentAlignment = Alignment.Center,
    ) {
        AsyncImage(
            model = extra.file,
            contentDescription = null,
            onError = { onBroken() },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private class ExtraSymbols(
    /** By lookup key. */
    val loaded: Map<String, ExtraSymbol>,
    val discard: (String) -> Unit,
)

/** Asks for the pictures of unknown notations; most texts have none and ask for nothing. */
@Composable
private fun rememberExtraSymbols(segments: List<ManaSegment>): ExtraSymbols {
    val source = LocalExtraSymbolSource.current
    val scope = rememberCoroutineScope()
    val keys = remember(segments) {
        segments.mapNotNull { (it as? ManaSegment.Unknown)?.lookupKey }.distinct()
    }
    // One map for as long as the text is shown, also while it changes (e.g. while typed): a
    // symbol already loaded is not loaded again, so its entry must survive.
    val loaded = remember(source) { mutableStateMapOf<String, ExtraSymbol>() }
    keys.forEach { wanted ->
        key(wanted) {
            LaunchedEffect(source, wanted) { source.load(wanted)?.let { loaded[wanted] = it } }
        }
    }
    return ExtraSymbols(loaded) { broken ->
        // The notation comes back as text.
        loaded.remove(broken)
        scope.launch { source.discard(broken) }
    }
}
