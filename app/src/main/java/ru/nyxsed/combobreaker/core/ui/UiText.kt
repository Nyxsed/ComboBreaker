package ru.nyxsed.combobreaker.core.ui

import androidx.annotation.StringRes
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.ThemeMode

/** User-facing texts for domain values. */

@StringRes
fun AppError.messageRes(): Int = when (this) {
    AppError.Network -> R.string.error_network
    is AppError.Remote -> R.string.error_remote
    AppError.NotFound -> R.string.error_not_found
    AppError.Storage -> R.string.error_storage
    AppError.InvalidData -> R.string.error_invalid_data
    AppError.Unknown -> R.string.error_unknown
}

@StringRes
fun DeckFormat.labelRes(): Int = when (this) {
    DeckFormat.STANDARD -> R.string.format_standard
    DeckFormat.PIONEER -> R.string.format_pioneer
    DeckFormat.MODERN -> R.string.format_modern
    DeckFormat.LEGACY -> R.string.format_legacy
    DeckFormat.VINTAGE -> R.string.format_vintage
    DeckFormat.PAUPER -> R.string.format_pauper
    DeckFormat.COMMANDER -> R.string.format_commander
    DeckFormat.OTHER -> R.string.format_other
}

@StringRes
fun DeckBoard.labelRes(): Int = when (this) {
    DeckBoard.MAIN -> R.string.board_main
    DeckBoard.SIDEBOARD -> R.string.board_sideboard
    DeckBoard.COMMANDER -> R.string.board_commander
    DeckBoard.MAYBEBOARD -> R.string.board_maybeboard
}

@StringRes
fun DeckSourceType.labelRes(): Int = when (this) {
    DeckSourceType.MANUAL -> R.string.source_manual
    DeckSourceType.TEXT -> R.string.source_text
    DeckSourceType.MOXFIELD -> R.string.source_moxfield
}

@StringRes
fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}
