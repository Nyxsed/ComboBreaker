package ru.nyxsed.combobreaker.core.ui.mana

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.content.res.ResourcesCompat
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.designsystem.theme.ManaPalette
import ru.nyxsed.combobreaker.core.domain.symbol.ManaFill
import ru.nyxsed.combobreaker.core.domain.symbol.ManaSymbol

/** Mana Font 1.18.0 from the app's resources, so symbols never need the network. */
val ManaFontFamily = FontFamily(Font(R.font.mana))

/** Glyph size relative to the circle: in a whole circle, and in a half of a hybrid one. */
private const val CIRCLE_GLYPH = 0.76f
private const val PHYREXIAN_SCALE = 1.1f
private const val HALF_GLYPH = 0.42f
private const val HALF_FIRST_CENTER = 0.31f
private const val HALF_SECOND_CENTER = 0.69f
private const val SNOW_UNDER_GLYPH = 0.82f
private const val SNOW_OVER_GLYPH = 0.76f

/**
 * Draws one symbol filling the smaller side of its space. It is drawn from the font, so it is
 * sharp at any size, and the same drawing serves text and mana costs. It has no description of
 * its own: whatever shows it names the notation.
 */
@Composable
fun ManaSymbolIcon(symbol: ManaSymbol, modifier: Modifier = Modifier, plainColor: Color = ManaPalette.glyphDark) {
    val context = LocalContext.current
    val typeface = remember(context) { ResourcesCompat.getFont(context, R.font.mana) ?: Typeface.DEFAULT }
    val paint = remember(typeface) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textAlign = Paint.Align.CENTER
        }
    }
    Canvas(modifier) {
        val side = size.minDimension
        val origin = Offset((size.width - side) / 2, (size.height - side) / 2)
        fun at(x: Float, y: Float) = origin + Offset(side * x, side * y)
        val center = at(0.5f, 0.5f)

        fun glyph(character: Char, where: Offset, height: Float, color: Color) =
            drawGlyph(paint, character, where, side * height, color)

        when (symbol) {
            is ManaSymbol.Plain -> glyph(symbol.glyph, center, 1f, plainColor)
            is ManaSymbol.Circle -> {
                drawCircle(ManaPalette.fill(symbol.fill), side / 2, center)
                val color = if (symbol.fill == ManaFill.UNTAP) ManaPalette.glyphLight else ManaPalette.glyphDark
                glyph(symbol.glyph, center, CIRCLE_GLYPH, color)
            }
            is ManaSymbol.Split -> {
                drawCircle(ManaPalette.fill(symbol.secondFill), side / 2, center)
                val upperLeft = Path().apply {
                    moveTo(origin.x, origin.y)
                    lineTo(origin.x + side, origin.y)
                    lineTo(origin.x, origin.y + side)
                    close()
                }
                clipPath(upperLeft) { drawCircle(ManaPalette.fill(symbol.firstFill), side / 2, center) }
                val scale = if (symbol.firstGlyph == symbol.secondGlyph) PHYREXIAN_SCALE else 1f
                glyph(symbol.firstGlyph, at(HALF_FIRST_CENTER, HALF_FIRST_CENTER), HALF_GLYPH * scale, ManaPalette.glyphDark)
                glyph(symbol.secondGlyph, at(HALF_SECOND_CENTER, HALF_SECOND_CENTER), HALF_GLYPH * scale, ManaPalette.glyphDark)
            }
            is ManaSymbol.Snow -> {
                drawCircle(ManaPalette.fill(ManaFill.GENERIC), side / 2, center)
                glyph(symbol.glyph, center, SNOW_UNDER_GLYPH, ManaPalette.glyphLight)
                glyph(symbol.glyph, center, SNOW_OVER_GLYPH, ManaPalette.snowGlyph)
            }
        }
    }
}

/** Draws [character] with its visible shape centered at [center] and no larger than [maxSize]. */
private fun DrawScope.drawGlyph(paint: Paint, character: Char, center: Offset, maxSize: Float, color: Color) {
    val text = character.toString()
    paint.color = color.toArgb()
    paint.textSize = maxSize
    val bounds = Rect()
    paint.getTextBounds(text, 0, 1, bounds)
    // The glyphs of the font differ in size: wider ones are fitted into the same square.
    val largest = maxOf(bounds.width(), bounds.height())
    if (largest > maxSize) {
        paint.textSize = maxSize * maxSize / largest
        paint.getTextBounds(text, 0, 1, bounds)
    }
    drawIntoCanvas { it.nativeCanvas.drawText(text, center.x, center.y - bounds.exactCenterY(), paint) }
}
