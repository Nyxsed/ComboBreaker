package ru.nyxsed.combobreaker.core.data.importer.moxfield

import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.integration.ImportWarning
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeck
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.model.CardFinish
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.MtgColor
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldCardDto
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldCardFaceDto
import ru.nyxsed.combobreaker.core.network.moxfield.MoxfieldDeckDto
import java.time.Instant

/** Maps a Moxfield v3 deck to the app's import model. Pure, no I/O. */
object MoxfieldDeckMapper {

    /** Moxfield board key -> app section. Unknown boards are reported, never mixed into others. */
    val BOARDS: Map<String, DeckBoard> = mapOf(
        "commanders" to DeckBoard.COMMANDER,
        "companions" to DeckBoard.COMPANION,
        "signatureSpells" to DeckBoard.SIGNATURE_SPELLS,
        "mainboard" to DeckBoard.MAIN,
        "sideboard" to DeckBoard.SIDEBOARD,
        "attractions" to DeckBoard.ATTRACTIONS,
        "contraptions" to DeckBoard.CONTRAPTIONS,
        "stickers" to DeckBoard.STICKERS,
        "planes" to DeckBoard.PLANES,
        "schemes" to DeckBoard.SCHEMES,
        "tokens" to DeckBoard.TOKENS,
    )

    /** Boards the app does not keep; they are left out without a warning. */
    private val IGNORED_BOARDS = setOf("maybeboard")

    /** Moxfield format key -> app format; unknown keys become [DeckFormat.OTHER]. */
    val FORMATS: Map<String, DeckFormat> = mapOf(
        "standard" to DeckFormat.STANDARD,
        "pioneer" to DeckFormat.PIONEER,
        "modern" to DeckFormat.MODERN,
        "legacy" to DeckFormat.LEGACY,
        "vintage" to DeckFormat.VINTAGE,
        "pauper" to DeckFormat.PAUPER,
        "commander" to DeckFormat.COMMANDER,
        "paupercommander" to DeckFormat.PAUPER_COMMANDER,
        "duel" to DeckFormat.DUEL_COMMANDER,
        "oathbreaker" to DeckFormat.OATHBREAKER,
        "predh" to DeckFormat.PREDH,
        "brawl" to DeckFormat.BRAWL,
        "standardbrawl" to DeckFormat.STANDARD_BRAWL,
        "historic" to DeckFormat.HISTORIC,
        "timeless" to DeckFormat.TIMELESS,
        "alchemy" to DeckFormat.ALCHEMY,
        "explorer" to DeckFormat.EXPLORER,
        "gladiator" to DeckFormat.GLADIATOR,
        "premodern" to DeckFormat.PREMODERN,
        "oldschool" to DeckFormat.OLD_SCHOOL,
        "penny" to DeckFormat.PENNY_DREADFUL,
    )

    fun map(dto: MoxfieldDeckDto, syncedAt: Instant): ImportedDeck {
        val warnings = mutableListOf<ImportWarning>()
        val cards = mutableListOf<ImportedDeckCard>()

        val unknownBoards = mutableListOf<String>()
        dto.boards.forEach { (key, board) ->
            if (key in IGNORED_BOARDS) return@forEach
            val section = BOARDS[key]
            if (section == null) {
                if (board.cards.isNotEmpty()) unknownBoards += key
                return@forEach
            }
            board.cards.values.forEach { entry ->
                if (entry.quantity > 0) {
                    cards += ImportedDeckCard(
                        cardName = entry.card.name.trim(),
                        quantity = entry.quantity,
                        board = section,
                        printing = entry.card.toPrinting(entry.finish),
                        cardData = entry.card.toCardData(),
                    )
                }
            }
        }
        if (unknownBoards.isNotEmpty()) warnings += ImportWarning.UnsupportedSections(unknownBoards.sorted())

        // Tokens created by the deck's cards (computed by Moxfield) unless the user listed them already.
        // The root `tokens` list also holds non-token related cards (e.g. Alchemy versions): skip them.
        val listedTokens = cards.filter { it.board == DeckBoard.TOKENS }.mapTo(mutableSetOf()) { it.cardName.lowercase() }
        dto.tokens
            .filter { it.isActualToken() }
            .filter { it.name.isNotBlank() && it.name.trim().lowercase() !in listedTokens }
            .distinctBy { it.name.trim().lowercase() }
            .forEach { token ->
                cards += ImportedDeckCard(
                    cardName = token.name.trim(),
                    quantity = 1,
                    board = DeckBoard.TOKENS,
                    printing = token.toPrinting(finish = null),
                    cardData = token.toCardData(),
                )
            }

        if (cards.none { it.board != DeckBoard.TOKENS }) throw AppException(AppError.EmptyDeckList)

        return ImportedDeck(
            source = DeckSource(
                type = DeckSourceType.MOXFIELD,
                externalUrl = dto.publicUrl ?: "https://moxfield.com/decks/${dto.publicId}",
                externalId = dto.publicId,
                author = dto.createdByUser?.let { it.displayName ?: it.userName },
                externalUpdatedAt = dto.lastUpdatedAtUtc?.let { runCatching { Instant.parse(it) }.getOrNull() },
                lastSyncedAt = syncedAt,
            ),
            cards = cards,
            // Moxfield returns the whole deck: every section is authoritative on re-import.
            providedBoards = DeckBoard.entries.toSet(),
            name = dto.name.trim().ifEmpty { null },
            format = dto.format?.let { FORMATS[it.lowercase()] ?: DeckFormat.OTHER },
            description = dto.description?.trim()?.ifEmpty { null },
            warnings = warnings,
        )
    }

    private const val SOURCE_KEY_PREFIX = "moxfield:"

    private val TOKEN_LAYOUTS = setOf("token", "double_faced_token", "emblem")

    /** Moxfield's `isToken` flag wins; without it the Scryfall layout decides. */
    private fun MoxfieldCardDto.isActualToken(): Boolean = isToken ?: (layout?.lowercase() in TOKEN_LAYOUTS)

    private fun MoxfieldCardDto.toPrinting(finish: String?) = CardPrinting(
        sourceCardId = id,
        printingId = scryfallId,
        setCode = set?.uppercase(),
        setName = setName,
        collectorNumber = cn,
        rarity = rarity,
        finish = when (finish?.lowercase()) {
            "foil" -> CardFinish.FOIL
            "etched" -> CardFinish.ETCHED
            "nonfoil" -> CardFinish.NONFOIL
            else -> null
        },
        flavorText = flavorText?.trim()?.ifEmpty { null },
    )

    private fun MoxfieldCardDto.toCardData() = ImportedCardData(
        // Observed in real responses: the same for all printings of a card (unlike `id`).
        sourceKey = uniqueCardId?.ifBlank { null }?.let { "$SOURCE_KEY_PREFIX$it" },
        manaCost = manaCost?.ifBlank { null } ?: cardFaces.mapNotNull { it.manaCost?.ifBlank { null } }
            .takeIf { it.isNotEmpty() }?.joinToString(" // "),
        manaValue = cmc,
        typeLine = typeLine?.ifBlank { null },
        oracleText = oracleText?.ifBlank { null } ?: facesText(),
        colors = colors.toColorSet(),
        colorIdentity = colorIdentity.toColorSet(),
        layout = layout,
        power = power?.ifBlank { null } ?: facesFigure { it.power },
        toughness = toughness?.ifBlank { null } ?: facesFigure { it.toughness },
    )

    private fun MoxfieldCardDto.facesFigure(figure: (MoxfieldCardFaceDto) -> String?): String? =
        cardFaces.mapNotNull { figure(it)?.ifBlank { null } }
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" // ")

    /** For multi-faced cards the rules text lives on the faces. */
    private fun MoxfieldCardDto.facesText(): String? =
        cardFaces
            .mapNotNull { face ->
                val text = face.oracleText?.ifBlank { null } ?: return@mapNotNull null
                listOfNotNull(face.name, text).joinToString("\n")
            }
            .takeIf { it.isNotEmpty() }
            ?.joinToString("\n\n")

    private fun List<String>.toColorSet(): Set<MtgColor> =
        mapNotNull { symbol -> symbol.firstOrNull()?.let(MtgColor::fromSymbol) }.toSet()
}
