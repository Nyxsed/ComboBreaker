package ru.nyxsed.combobreaker.core.data.combo

import ru.nyxsed.combobreaker.core.domain.integration.ComboProviderEntry
import ru.nyxsed.combobreaker.core.model.Combo
import ru.nyxsed.combobreaker.core.model.ComboCard
import ru.nyxsed.combobreaker.core.model.ComboCategory
import ru.nyxsed.combobreaker.core.model.ComboTemplate
import ru.nyxsed.combobreaker.core.model.ComboZone
import ru.nyxsed.combobreaker.core.network.spellbook.CommanderSpellbookApi
import ru.nyxsed.combobreaker.core.network.spellbook.SpellbookCombosDto
import ru.nyxsed.combobreaker.core.network.spellbook.SpellbookVariantDto

/** Maps Commander Spellbook responses to the app's combo model. Pure, no I/O. */
object SpellbookComboMapper {

    /** Utility features exist for the database's own bookkeeping and are not combo results. */
    private val UTILITY_FEATURES = setOf("HU", "PU")

    /** Order of result features: standalone effects first. */
    private val FEATURE_ORDER = listOf("S", "C", "H")

    private val ZONES = mapOf(
        "H" to ComboZone.HAND,
        "B" to ComboZone.BATTLEFIELD,
        "C" to ComboZone.COMMAND_ZONE,
        "E" to ComboZone.EXILE,
        "G" to ComboZone.GRAVEYARD,
        "L" to ComboZone.LIBRARY,
    )

    /** One page: each of the API's six lists keeps its own category. */
    fun entries(results: SpellbookCombosDto): List<ComboProviderEntry> =
        listOf(
            ComboCategory.INCLUDED to results.included,
            ComboCategory.INCLUDED_BY_CHANGING_COMMANDERS to results.includedByChangingCommanders,
            ComboCategory.ALMOST_INCLUDED to results.almostIncluded,
            ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS to results.almostIncludedByAddingColors,
            ComboCategory.ALMOST_INCLUDED_BY_CHANGING_COMMANDERS to results.almostIncludedByChangingCommanders,
            ComboCategory.ALMOST_INCLUDED_BY_ADDING_COLORS_AND_CHANGING_COMMANDERS to
                results.almostIncludedByAddingColorsAndChangingCommanders,
        ).flatMap { (category, variants) -> variants.map { ComboProviderEntry(category, combo(it)) } }

    fun combo(variant: SpellbookVariantDto): Combo = Combo(
        id = variant.id,
        cards = variant.uses.map { use ->
            ComboCard(
                name = use.card.name,
                oracleId = use.card.oracleId?.ifBlank { null },
                typeLine = use.card.typeLine?.ifBlank { null },
                imageUrl = use.card.imageUriFrontNormal?.takeIf { it.startsWith("https://") },
                quantity = use.quantity,
                mustBeCommander = use.mustBeCommander,
                zones = zones(use.zoneLocations),
                stateNotes = notes(
                    use.battlefieldCardState, use.exileCardState, use.libraryCardState, use.graveyardCardState,
                ),
            )
        },
        templates = variant.requires.map { requirement ->
            ComboTemplate(
                name = requirement.template.name,
                quantity = requirement.quantity,
                zones = zones(requirement.zoneLocations),
                stateNotes = notes(
                    requirement.battlefieldCardState, requirement.exileCardState,
                    requirement.libraryCardState, requirement.graveyardCardState,
                ),
            )
        },
        results = variant.produces
            .filterNot { it.feature.status in UTILITY_FEATURES }
            .sortedBy { FEATURE_ORDER.indexOf(it.feature.status).takeIf { index -> index >= 0 } ?: FEATURE_ORDER.size }
            .map { if (it.quantity > 1) "${it.quantity} × ${it.feature.name}" else it.feature.name },
        steps = variant.description.trim(),
        manaNeeded = variant.manaNeeded.trim(),
        easyPrerequisites = variant.easyPrerequisites.trim(),
        notablePrerequisites = variant.notablePrerequisites.trim(),
        notes = variant.notes.trim(),
        colorIdentity = variant.identity,
        // Unknown legality is not reported as "banned".
        isLegalInCommander = variant.legalities?.commander ?: true,
        isSpoiler = variant.spoiler,
        url = CommanderSpellbookApi.comboUrl(variant.id),
    )

    private fun zones(codes: List<String>) = codes.mapNotNull(ZONES::get)

    private fun notes(vararg states: String) = states.map { it.trim() }.filter { it.isNotEmpty() }
}
