package ru.nyxsed.combobreaker.core.data.mapper

import ru.nyxsed.combobreaker.core.database.entity.CardEntity
import ru.nyxsed.combobreaker.core.database.entity.CardRulingEntity
import ru.nyxsed.combobreaker.core.domain.deck.DeckColorIdentity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardRow
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckFaceRow
import ru.nyxsed.combobreaker.core.database.entity.DeckSourceEmbedded
import ru.nyxsed.combobreaker.core.database.entity.DeckSummaryRow
import ru.nyxsed.combobreaker.core.database.entity.DecklistRow
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupWithChanges
import ru.nyxsed.combobreaker.core.database.entity.PrintingEmbedded
import ru.nyxsed.combobreaker.core.database.entity.SideboardChangeWithCard
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Legality
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFaceCard
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.model.Decklist
import ru.nyxsed.combobreaker.core.model.Matchup
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.MatchupSideboardChange
import ru.nyxsed.combobreaker.core.model.MtgColor

fun DeckEntity.toModel(): Deck = Deck(
    id = id,
    name = name,
    format = format,
    description = description,
    notes = notes,
    source = source.toModel(),
    faceCardIds = listOfNotNull(faceCardId, secondFaceCardId),
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun DeckSourceEmbedded.toModel(): DeckSource = DeckSource(
    type = type,
    externalUrl = externalUrl,
    externalId = externalId,
    author = author,
    externalUpdatedAt = externalUpdatedAt,
    lastSyncedAt = lastSyncedAt,
)

fun DeckSource.toEmbedded(): DeckSourceEmbedded = DeckSourceEmbedded(
    type = type,
    externalUrl = externalUrl,
    externalId = externalId,
    author = author,
    externalUpdatedAt = externalUpdatedAt,
    lastSyncedAt = lastSyncedAt,
)

fun DeckSummaryRow.toModel(faceRows: List<DeckFaceRow> = emptyList()): DeckSummary = DeckSummary(
    deck = deck.toModel(),
    faceCards = faceRows.toFaceCards(deck.toModel().faceCardIds),
    deckCardCount = deckCardCount,
    sideboardCardCount = sideboardCount,
    commanderNames = commanderNames?.split('\n')?.filter { it.isNotBlank() }?.sorted().orEmpty(),
    colorIdentity = DeckColorIdentity.of(identityLetters.orEmpty().toColorSet(), hasCardData),
)

/** The printing of the most prominent section the face card is in (commander before main deck). */
private fun List<DeckFaceRow>.toFaceCards(faceCardIds: List<Long>): List<DeckFaceCard> =
    faceCardIds.mapNotNull { cardId ->
        filter { it.cardId == cardId }
            .minByOrNull { it.board.ordinal }
            ?.let { DeckFaceCard(cardId, it.name, it.printing.toModel()) }
    }

fun CardEntity.toModel(): Card = Card(
    id = id,
    name = name,
    oracleId = oracleId,
    sourceKey = sourceKey,
    manaCost = manaCost,
    manaValue = manaValue,
    typeLine = typeLine,
    oracleText = oracleText,
    colors = colors.toColorSet(),
    colorIdentity = colorIdentity.toColorSet(),
    layout = layout,
    power = power,
    toughness = toughness,
    legalities = legalities.toLegalities(),
    scryfallSyncedAt = scryfallSyncedAt,
    rulingsSyncedAt = rulingsSyncedAt,
)

fun CardRulingEntity.toModel(): CardRuling = CardRuling(source = source, publishedAt = publishedAt, comment = comment)

/** `"MODERN=LEGAL,VINTAGE=RESTRICTED"` -> map; entries the app does not know are ignored. */
fun String?.toLegalities(): Map<DeckFormat, Legality> =
    this.orEmpty().split(',').mapNotNull { pair ->
        val format = pair.substringBefore('=').let { name -> DeckFormat.entries.firstOrNull { it.name == name } }
        val legality = pair.substringAfter('=', "").let { name -> Legality.entries.firstOrNull { it.name == name } }
        if (format != null && legality != null) format to legality else null
    }.toMap()

/** The form [toLegalities] reads; `null` for no legalities, so that a stored value is not overwritten. */
fun Map<DeckFormat, Legality>.toLegalitiesString(): String? =
    takeIf { it.isNotEmpty() }?.entries?.sortedBy { it.key.ordinal }?.joinToString(",") { "${it.key.name}=${it.value.name}" }

fun DeckCardRow.toModel(): DeckCard = DeckCard(
    card = card.toModel(),
    quantity = quantity,
    board = board,
    printing = printing.toModel(),
    isProtected = isProtected,
)

/** Rows of one query (a consistent snapshot) grouped into decks. */
fun List<DecklistRow>.toDecklists(): List<Decklist> =
    groupBy { it.deckId }.map { (deckId, rows) ->
        Decklist(
            deckId = deckId,
            name = rows.first().deckName,
            format = rows.first().deckFormat,
            cards = rows.mapNotNull { row ->
                // A deck without cards in the requested sections has one row without a card.
                val card = row.card ?: return@mapNotNull null
                DeckCard(
                    card = card.toModel(),
                    quantity = row.quantity ?: return@mapNotNull null,
                    board = row.board ?: return@mapNotNull null,
                    printing = row.printing?.toModel() ?: CardPrinting.Unknown,
                )
            },
        )
    }

fun PrintingEmbedded.toModel(): CardPrinting = CardPrinting(
    sourceCardId = sourceCardId,
    printingId = printingId,
    setCode = setCode,
    setName = setName,
    collectorNumber = collectorNumber,
    rarity = rarity,
    finish = finish,
    flavorText = flavorText,
)

fun CardPrinting.toEmbedded(): PrintingEmbedded = PrintingEmbedded(
    sourceCardId = sourceCardId,
    printingId = printingId,
    setCode = setCode,
    setName = setName,
    collectorNumber = collectorNumber,
    rarity = rarity,
    finish = finish,
    flavorText = flavorText,
)

fun MatchupEntity.toModel(): Matchup = Matchup(
    id = id,
    deckId = deckId,
    opponentName = opponentName,
    format = format,
    notes = notes,
    notesOnTheDraw = notesOnTheDraw,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun MatchupWithChanges.toModel(): MatchupPlan = MatchupPlan(
    matchup = matchup.toModel(),
    changes = changes
        .map { it.toModel() }
        .sortedWith(
            compareBy<MatchupSideboardChange> { it.playOrder }
                .thenBy { it.action }
                .thenBy { it.card.name.lowercase() },
        ),
)

fun SideboardChangeWithCard.toModel(): MatchupSideboardChange = MatchupSideboardChange(
    id = change.id,
    matchupId = change.matchupId,
    card = card.toModel(),
    action = change.action,
    quantity = change.quantity,
    playOrder = change.playOrder,
)

/** `"UG"` -> {BLUE, GREEN}; unknown symbols are ignored. */
fun String.toColorSet(): Set<MtgColor> = mapNotNull(MtgColor::fromSymbol).toSet()

/** Colors as symbols in canonical WUBRG order, e.g. {GREEN, BLUE} -> `"UG"`. */
fun Set<MtgColor>.toColorString(): String =
    MtgColor.entries.filter { it in this }.joinToString(separator = "") { it.symbol.toString() }
