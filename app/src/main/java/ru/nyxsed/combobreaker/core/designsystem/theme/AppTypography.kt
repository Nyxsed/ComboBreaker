package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * The typography of a theme. Only headings differ in family: the text about cards, advice and
 * combos is the same readable sans-serif everywhere. Fonts are those of the device, so they cover
 * both languages of the app and need no files of their own.
 */
@Immutable
data class AppTypography(
    val material: Typography,
    /** Headers of sections inside lists. */
    val sectionTitle: TextStyle,
    /** Short technical captions: badges and figures. Never the main text about a card. */
    val technicalLabel: TextStyle,
)

private val Base = Typography()

private fun headings(change: (TextStyle) -> TextStyle) = Base.copy(
    displaySmall = change(Base.displaySmall),
    headlineLarge = change(Base.headlineLarge),
    headlineMedium = change(Base.headlineMedium),
    headlineSmall = change(Base.headlineSmall),
    titleLarge = change(Base.titleLarge),
)

internal val MoxfieldTypography = headings { it.copy(fontWeight = FontWeight.SemiBold) }.let { material ->
    AppTypography(
        material = material,
        sectionTitle = material.titleSmall.copy(fontWeight = FontWeight.SemiBold),
        technicalLabel = material.labelMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Heavy serif headings, the voice of a printed volume. */
internal val StardustTypography = headings {
    it.copy(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Black, letterSpacing = 0.2.sp)
}.let { material ->
    AppTypography(
        material = material,
        sectionTitle = material.titleMedium.copy(
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Black,
            fontStyle = FontStyle.Italic,
            letterSpacing = 0.4.sp,
        ),
        technicalLabel = material.labelMedium.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp),
    )
}

private val Condensed = FontFamily(
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Normal),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Medium),
    Font(DeviceFontFamilyName("sans-serif-condensed"), FontWeight.Bold),
)

/** Condensed headings; monospace only for short technical captions. */
internal val NightCityTypography = headings {
    it.copy(fontFamily = Condensed, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
}.let { material ->
    AppTypography(
        material = material,
        sectionTitle = material.titleMedium.copy(
            fontFamily = Condensed,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp,
        ),
        technicalLabel = material.labelMedium.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
        ),
    )
}
