package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.ui.graphics.Color
import ru.nyxsed.combobreaker.core.domain.symbol.ManaFill

/**
 * Colors of mana symbols, from the CSS of Mana Font. They are part of the game's notation, so no
 * theme changes them.
 */
object ManaPalette {
    /** A glyph on a light circle. */
    val glyphDark = Color(0xFF111111)
    val glyphLight = Color(0xFFFFFFFF)
    val snowGlyph = Color(0xFF333333)

    fun fill(fill: ManaFill): Color = Color(
        when (fill) {
            ManaFill.GENERIC -> 0xFFBEB9B2
            ManaFill.WHITE -> 0xFFF0F2C0
            ManaFill.BLUE -> 0xFFB5CDE3
            ManaFill.BLACK -> 0xFFACA29A
            ManaFill.RED -> 0xFFDB8664
            ManaFill.GREEN -> 0xFF93B483
            ManaFill.UNTAP -> 0xFF111111
            ManaFill.HALF_COLORLESS -> 0xFFD0C6BB
            ManaFill.HALF_WHITE -> 0xFFFDFBCE
            ManaFill.HALF_BLUE -> 0xFFBCDAF7
            ManaFill.HALF_BLACK -> 0xFFA7999E
            ManaFill.HALF_RED -> 0xFFF19B79
            ManaFill.HALF_GREEN -> 0xFF9FCBA6
        },
    )
}

/** The drawing color of the app's own vector icons; whatever shows an icon tints it. */
val IconInk = Color(0xFF000000)
