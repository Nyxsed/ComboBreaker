package ru.nyxsed.combobreaker.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import ru.nyxsed.combobreaker.R
import ru.nyxsed.combobreaker.core.domain.deck.CardTypeCategory
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.model.CardFinish
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.ThemeMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** User-facing texts for domain values. */

@StringRes
fun AppError.messageRes(): Int = when (this) {
    AppError.Network -> R.string.error_network
    is AppError.Remote -> R.string.error_remote
    AppError.NotFound -> R.string.error_not_found
    AppError.Storage -> R.string.error_storage
    AppError.InvalidData -> R.string.error_invalid_data
    AppError.UnsupportedLink -> R.string.error_unsupported_link
    AppError.DeckNotAvailable -> R.string.error_deck_not_available
    AppError.NotAWishlist -> R.string.error_not_a_wishlist
    AppError.EmptyDeckList -> R.string.error_empty_deck_list
    AppError.DeckNameRequired -> R.string.error_deck_name_required
    AppError.OpponentNameRequired -> R.string.error_opponent_name_required
    AppError.InvalidSideboardPlan -> R.string.error_invalid_sideboard_plan
    AppError.Timeout -> R.string.error_timeout
    is AppError.RateLimited -> R.string.error_rate_limited
    AppError.DeckTooLarge -> R.string.error_deck_too_large
    AppError.InvalidQuery -> R.string.error_invalid_query
    AppError.Unknown -> R.string.error_unknown
}

/** The full error text, including values such as the HTTP code or the time to wait. */
@Composable
fun AppError.message(): String = when (this) {
    is AppError.RateLimited -> stringResource(messageRes(), retryAfterSeconds.toInt())
    else -> stringResource(messageRes())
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
    DeckFormat.PAUPER_COMMANDER -> R.string.format_pauper_commander
    DeckFormat.DUEL_COMMANDER -> R.string.format_duel_commander
    DeckFormat.OATHBREAKER -> R.string.format_oathbreaker
    DeckFormat.PREDH -> R.string.format_predh
    DeckFormat.BRAWL -> R.string.format_brawl
    DeckFormat.STANDARD_BRAWL -> R.string.format_standard_brawl
    DeckFormat.HISTORIC -> R.string.format_historic
    DeckFormat.TIMELESS -> R.string.format_timeless
    DeckFormat.ALCHEMY -> R.string.format_alchemy
    DeckFormat.EXPLORER -> R.string.format_explorer
    DeckFormat.GLADIATOR -> R.string.format_gladiator
    DeckFormat.PREMODERN -> R.string.format_premodern
    DeckFormat.OLD_SCHOOL -> R.string.format_old_school
    DeckFormat.PENNY_DREADFUL -> R.string.format_penny_dreadful
    DeckFormat.OTHER -> R.string.format_other
}

@StringRes
fun DeckBoard.labelRes(): Int = when (this) {
    DeckBoard.COMMANDER -> R.string.board_commander
    DeckBoard.COMPANION -> R.string.board_companion
    DeckBoard.SIGNATURE_SPELLS -> R.string.board_signature_spells
    DeckBoard.MAIN -> R.string.board_main
    DeckBoard.SIDEBOARD -> R.string.board_sideboard
    DeckBoard.ATTRACTIONS -> R.string.board_attractions
    DeckBoard.CONTRAPTIONS -> R.string.board_contraptions
    DeckBoard.STICKERS -> R.string.board_stickers
    DeckBoard.PLANES -> R.string.board_planes
    DeckBoard.SCHEMES -> R.string.board_schemes
    DeckBoard.TOKENS -> R.string.board_tokens
}

@StringRes
fun CardFinish.labelRes(): Int = when (this) {
    CardFinish.NONFOIL -> R.string.finish_nonfoil
    CardFinish.FOIL -> R.string.finish_foil
    CardFinish.ETCHED -> R.string.finish_etched
}

/** Label of a Scryfall rarity key; `null` for a value the app does not know. */
@StringRes
fun rarityLabelRes(rarity: String): Int? = when (rarity.lowercase()) {
    "common" -> R.string.rarity_common
    "uncommon" -> R.string.rarity_uncommon
    "rare" -> R.string.rarity_rare
    "mythic" -> R.string.rarity_mythic
    "special" -> R.string.rarity_special
    "bonus" -> R.string.rarity_bonus
    else -> null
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

/** Date and time in the current locale and time zone. */
fun Instant.formatAsLocalDateTime(zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(atZone(zone))

/** Date in the current locale and time zone, e.g. "May 12, 2026". */
fun Instant.formatAsLocalDate(zone: ZoneId = ZoneId.systemDefault()): String =
    // The formatter is not cached: it captures the locale, which can change while the app is running.
    DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(atZone(zone))

@StringRes
fun CardTypeCategory.labelRes(): Int = when (this) {
    CardTypeCategory.PLANESWALKER -> R.string.card_type_planeswalkers
    CardTypeCategory.CREATURE -> R.string.card_type_creatures
    CardTypeCategory.SORCERY -> R.string.card_type_sorceries
    CardTypeCategory.INSTANT -> R.string.card_type_instants
    CardTypeCategory.ARTIFACT -> R.string.card_type_artifacts
    CardTypeCategory.ENCHANTMENT -> R.string.card_type_enchantments
    CardTypeCategory.LAND -> R.string.card_type_lands
    CardTypeCategory.OTHER -> R.string.card_type_other
}
