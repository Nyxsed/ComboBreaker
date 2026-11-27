package ru.nyxsed.combobreaker.feature.combos

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboZone
import ru.nyxsed.combobreaker.core.model.MissingPieces

/** User-facing texts of combo values. */

@StringRes
fun ComboCategory.labelRes(): Int = when (this) {
    ComboCategory.INCLUDED -> R.string.combo_category_included
    ComboCategory.INCLUDED_BY_CHANGING_COMMANDERS -> R.string.combo_category_included_other_commander
    ComboCategory.ALMOST_INCLUDED -> R.string.combo_category_almost
    ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS -> R.string.combo_category_almost_colors
    ComboCategory.ALMOST_INCLUDED_BY_CHANGING_COMMANDERS -> R.string.combo_category_almost_commander
    ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS_AND_CHANGING_COMMANDERS ->
        R.string.combo_category_almost_colors_commander
}

@StringRes
fun ComboCategory.explanationRes(): Int = when (this) {
    ComboCategory.INCLUDED -> R.string.combo_category_included_explanation
    ComboCategory.INCLUDED_BY_CHANGING_COMMANDERS -> R.string.combo_category_included_other_commander_explanation
    ComboCategory.ALMOST_INCLUDED -> R.string.combo_category_almost_explanation
    ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS -> R.string.combo_category_almost_colors_explanation
    ComboCategory.ALMOST_INCLUDED_BY_CHANGING_COMMANDERS -> R.string.combo_category_almost_commander_explanation
    ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS_AND_CHANGING_COMMANDERS ->
        R.string.combo_category_almost_colors_commander_explanation
}

@StringRes
fun ComboZone.labelRes(): Int = when (this) {
    ComboZone.HAND -> R.string.zone_hand
    ComboZone.BATTLEFIELD -> R.string.zone_battlefield
    ComboZone.COMMAND_ZONE -> R.string.zone_command
    ComboZone.EXILE -> R.string.zone_exile
    ComboZone.GRAVEYARD -> R.string.zone_graveyard
    ComboZone.LIBRARY -> R.string.zone_library
}

/** The databases do not name combos, so a combo is titled by its pieces. */
@Composable
fun comboTitle(combo: Combo): String {
    val cards = combo.cards.map { if (it.quantity > 1) "${it.quantity} × ${it.name}" else it.name }
    val templates = combo.templates.map { stringResource(R.string.combo_template, it.name) }
    return (cards + templates).joinToString(" + ")
}

/** "Missing: …"; `null` for combos with all pieces. */
@Composable
fun missingText(missing: MissingPieces): String? = when {
    missing.cards.isNotEmpty() -> stringResource(
        R.string.combo_missing,
        missing.cards.joinToString(", ") { if (it.quantity > 1) "${it.quantity} × ${it.name}" else it.name },
    )
    missing.templates.size == 1 -> stringResource(R.string.combo_missing_template, missing.templates.single())
    missing.templates.isNotEmpty() ->
        stringResource(R.string.combo_missing_one_of_templates, missing.templates.joinToString("; "))
    else -> null
}
