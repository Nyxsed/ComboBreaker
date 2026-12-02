package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.ui.graphics.Color

/** Colors of the price search that no theme changes: the shop's own header and the shine of a foil. */
object PricePalette {
    /** The header of topdeck.ru, which its logo is drawn for (`--theme-header` of the site). */
    val topdeckHeader = Color(40, 75, 114)
    val onTopdeckHeader = Color.White

    /** A rainbow readable on dark surfaces. It ends with its first color, so it can repeat. */
    val foilOnDark = listOf(0xFFFF6B8B, 0xFFFFC24D, 0xFF8EE66B, 0xFF4DD6FF, 0xFFB58CFF, 0xFFFF6B8B).map(::Color)

    /** The same rainbow, darker, for light surfaces. */
    val foilOnLight = listOf(0xFFC2185B, 0xFFB35C00, 0xFF2E7D32, 0xFF01739B, 0xFF6A3FC4, 0xFFC2185B).map(::Color)
}
