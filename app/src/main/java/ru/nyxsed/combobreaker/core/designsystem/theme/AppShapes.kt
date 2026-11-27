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

/** Rounded on one diagonal, sharp on the other: the movement of a manga panel. */
private fun slanted(large: Dp, small: Dp) =
    RoundedCornerShape(topStart = large, topEnd = small, bottomEnd = large, bottomStart = small)

internal val StardustShapes = AppShapes(
    material = Shapes(
        extraSmall = slanted(8.dp, 2.dp),
        small = slanted(10.dp, 2.dp),
        medium = slanted(16.dp, 4.dp),
        large = slanted(18.dp, 4.dp),
        extraLarge = slanted(24.dp, 6.dp),
    ),
    card = slanted(16.dp, 4.dp),
    button = slanted(14.dp, 3.dp),
    field = slanted(10.dp, 2.dp),
    chip = slanted(10.dp, 2.dp),
    badge = slanted(8.dp, 1.dp),
    indicator = slanted(14.dp, 3.dp),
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
