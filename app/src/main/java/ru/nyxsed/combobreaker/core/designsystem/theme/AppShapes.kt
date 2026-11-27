package ru.nyxsed.combobreaker.core.designsystem.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The shapes of a theme. [material] feeds the Material components. */
@Immutable
data class AppShapes(
    val material: Shapes,
    val card: CornerBasedShape,
    val button: CornerBasedShape,
    val field: CornerBasedShape,
    val chip: CornerBasedShape,
    val badge: CornerBasedShape,
    /** The mark of the chosen tab. */
    val indicator: CornerBasedShape,
    val borderWidth: Dp,
    val cardElevation: Dp,
)

/**
 * Corners of a card picture, the same in every theme: a theme must not cut or reshape the
 * picture of a card. Relative to the width, like on a printed card.
 */
val CardPictureShape = RoundedCornerShape(percent = 5)

/** Moxfield: even, quiet rounding of 8–12 dp. */
internal val MoxfieldShapes = AppShapes(
    material = Shapes(
        extraSmall = RoundedCornerShape(8.dp),
        small = RoundedCornerShape(8.dp),
        medium = RoundedCornerShape(10.dp),
        large = RoundedCornerShape(12.dp),
        extraLarge = RoundedCornerShape(16.dp),
    ),
    card = RoundedCornerShape(10.dp),
    button = RoundedCornerShape(8.dp),
    field = RoundedCornerShape(8.dp),
    chip = RoundedCornerShape(8.dp),
    badge = RoundedCornerShape(6.dp),
    indicator = RoundedCornerShape(10.dp),
    borderWidth = 1.dp,
    cardElevation = 1.dp,
)

/** Stardust: only rounded corners, all four alike, and rounder than in the calm theme. */
internal val StardustShapes = AppShapes(
    material = Shapes(
        extraSmall = RoundedCornerShape(10.dp),
        small = RoundedCornerShape(12.dp),
        medium = RoundedCornerShape(18.dp),
        large = RoundedCornerShape(20.dp),
        extraLarge = RoundedCornerShape(26.dp),
    ),
    card = RoundedCornerShape(18.dp),
    button = RoundedCornerShape(16.dp),
    field = RoundedCornerShape(14.dp),
    chip = RoundedCornerShape(14.dp),
    badge = RoundedCornerShape(10.dp),
    indicator = RoundedCornerShape(16.dp),
    borderWidth = 1.5.dp,
    cardElevation = 2.dp,
)

/** Cut corners on one diagonal. */
private fun cut(size: Dp) = CutCornerShape(topStart = size, topEnd = 0.dp, bottomEnd = size, bottomStart = 0.dp)

internal val NightCityShapes = AppShapes(
    material = Shapes(
        extraSmall = CutCornerShape(topStart = 0.dp, topEnd = 4.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
        small = cut(6.dp),
        medium = cut(8.dp),
        large = cut(8.dp),
        extraLarge = cut(8.dp),
    ),
    card = cut(8.dp),
    button = cut(8.dp),
    field = CutCornerShape(topStart = 0.dp, topEnd = 6.dp, bottomEnd = 0.dp, bottomStart = 0.dp),
    chip = cut(5.dp),
    badge = cut(4.dp),
    indicator = cut(6.dp),
    borderWidth = 1.dp,
    cardElevation = 0.dp,
)
