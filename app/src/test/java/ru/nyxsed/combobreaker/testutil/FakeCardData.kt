package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import ru.nyxsed.combobreaker.core.domain.card.CardNames
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.CardBatch
import ru.nyxsed.combobreaker.core.domain.integration.CardDataSource
import ru.nyxsed.combobreaker.core.domain.integration.CardSearchPage
import ru.nyxsed.combobreaker.core.domain.integration.ImportedCardData
import ru.nyxsed.combobreaker.core.domain.integration.PrintingBatch
import ru.nyxsed.combobreaker.core.domain.integration.PrintingRef
import ru.nyxsed.combobreaker.core.domain.integration.ScryfallCard
import ru.nyxsed.combobreaker.core.domain.repository.CardRepository
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.CardPrinting
import ru.nyxsed.combobreaker.core.model.CardRuling
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.Legality

/** A card database with the cards a test adds; it never touches the network. */
class FakeCardDataSource : CardDataSource {
    private val cards = mutableMapOf<String, ScryfallCard>()
    val rulingsOf = mutableMapOf<String, List<CardRuling>>()

    /** Makes the next requests fail. */
    var failure: AppError? = null
    var rulingsFailure: AppError? = null

    val lookups = mutableListOf<List<String>>()
    val printingLookups = mutableListOf<List<PrintingRef>>()
    val searches = mutableListOf<Pair<String, Int>>()
    var searchPages: List<List<ScryfallCard>> = emptyList()

    fun add(
        name: String,
        legalities: Map<DeckFormat, Legality> = emptyMap(),
        typeLine: String = "Sorcery",
        setCode: String? = null,
        collectorNumber: String? = null,
    ): ScryfallCard {
        val card = ScryfallCard(
            id = "id-${CardNames.identityKey(name)}",
            name = name,
            data = ImportedCardData(typeLine = typeLine, legalities = legalities.ifEmpty { mapOf(DeckFormat.MODERN to Legality.LEGAL) }),
            printing = CardPrinting(
                printingId = "id-${CardNames.identityKey(name)}",
                setCode = setCode,
                collectorNumber = collectorNumber,
            ),
        )
        cards[CardNames.identityKey(name)] = card
        return card
    }

    override suspend fun findByNames(names: List<String>): AppResult<CardBatch> {
        lookups += names
        failure?.let { return AppResult.Failure(it) }
        val found = names.mapNotNull { cards[CardNames.identityKey(it)] }
        val foundKeys = found.map { CardNames.identityKey(it.name) }.toSet()
        return AppResult.Success(CardBatch(found, names.filter { CardNames.identityKey(it) !in foundKeys }))
    }

    override suspend fun findByPrintings(printings: List<PrintingRef>): AppResult<PrintingBatch> {
        printingLookups += printings
        failure?.let { return AppResult.Failure(it) }
        val byPrinting = cards.values.associateBy { card ->
            PrintingRef(card.printing.setCode.orEmpty().uppercase(), card.printing.collectorNumber.orEmpty())
        }
        val found = printings.mapNotNull { ref -> byPrinting[ref]?.let { ref to it } }.toMap()
        return AppResult.Success(PrintingBatch(found, printings.filter { it !in found }))
    }

    override suspend fun search(query: String, page: Int): AppResult<CardSearchPage> {
        searches += query to page
        failure?.let { return AppResult.Failure(it) }
        val cards = searchPages.getOrNull(page - 1).orEmpty()
        return AppResult.Success(CardSearchPage(cards, searchPages.sumOf { it.size }, hasMore = page < searchPages.size))
    }

    override suspend fun card(scryfallId: String): AppResult<ScryfallCard> {
        failure?.let { return AppResult.Failure(it) }
        return cards.values.firstOrNull { it.id == scryfallId }?.let { AppResult.Success(it) }
            ?: AppResult.Failure(AppError.NotFound)
    }

    override suspend fun rulings(scryfallId: String): AppResult<List<CardRuling>> {
        rulingsFailure?.let { return AppResult.Failure(it) }
        return AppResult.Success(rulingsOf[scryfallId].orEmpty())
    }
}

/** What the library stores about cards, in memory. */
class FakeCardRepository : CardRepository {
    val savedData = mutableMapOf<Long, ImportedCardData>()
    private val rulings = MutableStateFlow<Map<Long, List<CardRuling>>>(emptyMap())

    override fun observeRulings(cardId: Long): Flow<List<CardRuling>> = rulings.map { it[cardId].orEmpty() }

    var inDecks: List<Card> = emptyList()

    override suspend fun getCardsInDecks(): AppResult<List<Card>> = AppResult.Success(inDecks)

    override suspend fun saveCardData(data: Map<Long, ImportedCardData>): AppResult<Unit> {
        savedData += data
        return AppResult.Success(Unit)
    }

    override suspend fun saveRulings(cardId: Long, rulings: List<CardRuling>): AppResult<Unit> {
        this.rulings.value = this.rulings.value + (cardId to rulings)
        return AppResult.Success(Unit)
    }
}
