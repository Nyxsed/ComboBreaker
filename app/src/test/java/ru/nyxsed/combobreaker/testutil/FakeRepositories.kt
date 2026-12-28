package ru.nyxsed.combobreaker.testutil

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppException
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.CardFinderSettingsRepository
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchupCommentRepository
import ru.nyxsed.combobreaker.core.domain.repository.MatchGameRepository
import ru.nyxsed.combobreaker.core.domain.repository.SeenAuctionMatch
import ru.nyxsed.combobreaker.core.domain.repository.WishlistAuctionRepository
import ru.nyxsed.combobreaker.core.domain.matchup.seenCards
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.MatchGame
import ru.nyxsed.combobreaker.core.model.MatchupComment
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.domain.repository.MatchupContent
import ru.nyxsed.combobreaker.core.domain.repository.MatchupRepository
import ru.nyxsed.combobreaker.core.domain.repository.AppThemeRepository
import ru.nyxsed.combobreaker.core.model.AppTheme
import ru.nyxsed.combobreaker.core.model.AppThemeSettings
import ru.nyxsed.combobreaker.core.model.Deck
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckSummary
import ru.nyxsed.combobreaker.core.model.Decklist
import ru.nyxsed.combobreaker.core.model.MatchupPlan
import ru.nyxsed.combobreaker.core.model.ThemeMode

/** In-memory test doubles of domain repositories. Set [failure] to make the next collection fail. */

class FakeDeckRepository : DeckRepository {
    val summaries = MutableStateFlow<List<DeckSummary>>(emptyList())
    val decks = MutableStateFlow<Map<Long, Deck>>(emptyMap())
    val cards = MutableStateFlow<Map<Long, List<DeckCard>>>(emptyMap())
    var failure: AppError? = null
    var writeFailure: AppError? = null

    val created = mutableListOf<DeckContent>()
    val updated = mutableListOf<Pair<Long, DeckContent>>()
    val deleted = mutableListOf<Long>()
    var nextId = 100L

    override fun observeDeckSummaries(): Flow<List<DeckSummary>> = failingOr(summaries)

    override fun observeDeck(deckId: Long): Flow<Deck?> = failingOr(decks.map { it[deckId] })

    override fun observeDeckCards(deckId: Long): Flow<List<DeckCard>> =
        failingOr(cards.map { it[deckId].orEmpty() })

    override fun observeDecklists(boards: Set<DeckBoard>): Flow<List<Decklist>> = failingOr(
        combine(decks, cards) { allDecks, allCards ->
            allDecks.values.sortedBy { it.id }.map { deck ->
                Decklist(
                    deck.id,
                    deck.name,
                    allCards[deck.id].orEmpty().filter { it.board in boards },
                    deck.format,
                )
            }
        },
    )

    override suspend fun createDeck(content: DeckContent): AppResult<Long> = write {
        created += content
        nextId++
    }

    override suspend fun updateDeckContent(deckId: Long, content: DeckContent): AppResult<Unit> = write {
        updated += deckId to content
    }

    val cardsUpdated = mutableListOf<Triple<Long, List<ImportedDeckCard>, Set<DeckBoard>>>()

    override suspend fun updateDeckCards(
        deckId: Long,
        cards: List<ImportedDeckCard>,
        replacedBoards: Set<DeckBoard>,
    ): AppResult<Unit> = write {
        cardsUpdated += Triple(deckId, cards, replacedBoards)
    }

    override suspend fun deleteDeck(deckId: Long): AppResult<Unit> = write {
        deleted += deckId
        summaries.update { list -> list.filterNot { it.deck.id == deckId } }
    }

    override suspend fun assignMissingFaceCards(): AppResult<Unit> = write { }

    val faceCardChanges = mutableListOf<Pair<Long, Long?>>()

    override suspend fun setFaceCard(deckId: Long, cardId: Long?): AppResult<Unit> = write {
        faceCardChanges += deckId to cardId
        decks.update { map ->
            map[deckId]?.let { deck ->
                map + (deckId to deck.copy(faceCardIds = listOfNotNull(cardId)))
            } ?: map
        }
    }

    override suspend fun updateNotes(deckId: Long, notes: String?): AppResult<Unit> = write {
        decks.update { map -> map[deckId]?.let { map + (deckId to it.copy(notes = notes)) } ?: map }
    }

    private fun <T> write(block: () -> T): AppResult<T> {
        writeFailure?.let { return AppResult.Failure(it) }
        return AppResult.Success(block())
    }

    private fun <T> failingOr(source: Flow<T>): Flow<T> = flow {
        failure?.let { throw AppException(it) }
        emitAll(source)
    }
}

class FakeMatchupRepository : MatchupRepository {
    val plans = MutableStateFlow<List<MatchupPlan>>(emptyList())
    var writeFailure: AppError? = null

    val created = mutableListOf<MatchupContent>()
    val updated = mutableListOf<Pair<Long, MatchupContent>>()
    val copied = mutableListOf<Pair<Long, String>>()
    val deleted = mutableListOf<Long>()
    var nextId = 500L

    override fun observeDeckMatchups(deckId: Long): Flow<List<MatchupPlan>> =
        plans.map { list -> list.filter { it.matchup.deckId == deckId } }

    override suspend fun getMatchup(matchupId: Long): AppResult<MatchupPlan> =
        plans.value.firstOrNull { it.matchup.id == matchupId }?.let { AppResult.Success(it) }
            ?: AppResult.Failure(AppError.NotFound)

    override suspend fun createMatchup(content: MatchupContent): AppResult<Long> = write {
        created += content
        nextId++
    }

    override suspend fun updateMatchup(matchupId: Long, content: MatchupContent): AppResult<Unit> = write {
        updated += matchupId to content
    }

    override suspend fun copyMatchup(matchupId: Long, newOpponentName: String): AppResult<Long> = write {
        copied += matchupId to newOpponentName
        nextId++
    }

    override suspend fun deleteMatchup(matchupId: Long): AppResult<Unit> = write {
        deleted += matchupId
        plans.update { list -> list.filterNot { it.matchup.id == matchupId } }
    }

    private fun <T> write(block: () -> T): AppResult<T> {
        writeFailure?.let { return AppResult.Failure(it) }
        return AppResult.Success(block())
    }
}

class FakeMatchupCommentRepository : MatchupCommentRepository {
    val comments = MutableStateFlow<List<MatchupComment>>(emptyList())
    var writeFailure: AppError? = null
    private var nextId = 1L

    override fun observeComments(matchupId: Long): Flow<List<MatchupComment>> =
        comments.map { list -> list.filter { it.matchupId == matchupId } }

    override suspend fun addComment(matchupId: Long, text: String): AppResult<Unit> = write {
        val id = nextId++
        comments.update { it + MatchupComment(id, matchupId, text.trim(), TestData.CLOCK.instant()) }
    }

    override suspend fun updateComment(commentId: Long, text: String): AppResult<Unit> = write {
        comments.update { list -> list.map { if (it.id == commentId) it.copy(text = text.trim()) else it } }
    }

    override suspend fun deleteComment(commentId: Long): AppResult<Unit> = write {
        comments.update { list -> list.filterNot { it.id == commentId } }
    }

    private fun write(block: () -> Unit): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        block()
        return AppResult.Success(Unit)
    }
}

class FakeMatchGameRepository : MatchGameRepository {
    val games = MutableStateFlow<List<MatchGame>>(emptyList())
    var writeFailure: AppError? = null
    private var nextId = 1L

    override fun observeGames(matchupId: Long): Flow<List<MatchGame>> =
        games.map { list ->
            list.filter { it.matchupId == matchupId }
                .sortedWith(compareByDescending<MatchGame> { it.playedAt }.thenByDescending { it.id })
        }

    override suspend fun addGame(
        deckId: Long,
        matchupId: Long,
        gameNumber: Int,
        result: GameResult,
        playOrder: PlayOrder,
        seenCards: List<String>,
    ): AppResult<Unit> = write {
        val id = nextId++
        games.update {
            it + MatchGame(
                id = id,
                deckId = deckId,
                matchupId = matchupId,
                gameNumber = gameNumber,
                result = result,
                playOrder = playOrder,
                seenCards = seenCards,
                playedAt = TestData.CLOCK.instant().plusMillis(id),
            )
        }
    }

    override suspend fun updateGame(
        deckId: Long,
        matchupId: Long,
        gameId: Long,
        result: GameResult,
        playOrder: PlayOrder,
        seenCards: List<String>,
    ): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        val exists = games.value.any { it.id == gameId && it.deckId == deckId && it.matchupId == matchupId }
        if (!exists) return AppResult.Failure(AppError.NotFound)
        games.update { list ->
            list.map { game ->
                if (game.id == gameId) {
                    game.copy(
                        result = result,
                        playOrder = playOrder,
                        seenCards = seenCards,
                    )
                } else {
                    game
                }
            }
        }
        return AppResult.Success(Unit)
    }

    override suspend fun deleteGame(gameId: Long): AppResult<Unit> = write {
        games.update { list -> list.filterNot { it.id == gameId } }
    }

    override suspend fun seenCards(matchupId: Long): AppResult<List<String>> = AppResult.Success(
        games.value.filter { it.matchupId == matchupId }
            .sortedWith(compareByDescending<MatchGame> { it.playedAt }.thenByDescending { it.id })
            .seenCards(),
    )

    private fun write(block: () -> Unit): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        block()
        return AppResult.Success(Unit)
    }
}

class FakeWishlistAuctionRepository : WishlistAuctionRepository {
    var stored = mutableListOf<SeenAuctionMatch>()
    var writeFailure: AppError? = null

    override suspend fun seen(): AppResult<List<SeenAuctionMatch>> = AppResult.Success(stored.toList())

    override suspend fun replaceSeen(matches: List<SeenAuctionMatch>): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        stored = matches.toMutableList()
        return AppResult.Success(Unit)
    }
}

class FakeCardFinderSettingsRepository : CardFinderSettingsRepository {
    override val sameFormatOnly = MutableStateFlow(false)
    var writeFailure: AppError? = null

    override suspend fun setSameFormatOnly(enabled: Boolean): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        sameFormatOnly.value = enabled
        return AppResult.Success(Unit)
    }

    override val includeBasicLands = MutableStateFlow(true)

    override suspend fun setIncludeBasicLands(enabled: Boolean): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        includeBasicLands.value = enabled
        return AppResult.Success(Unit)
    }
}

class FakeAppThemeRepository : AppThemeRepository {
    private val state = MutableStateFlow(AppThemeSettings())
    var writeFailure: AppError? = null

    override val settings: Flow<AppThemeSettings> = state

    override suspend fun setTheme(theme: AppTheme): AppResult<Unit> =
        write { state.update { it.copy(theme = theme) } }

    override suspend fun setThemeMode(mode: ThemeMode): AppResult<Unit> =
        write { state.update { it.copy(themeMode = mode) } }

    private fun write(block: () -> Unit): AppResult<Unit> {
        writeFailure?.let { return AppResult.Failure(it) }
        block()
        return AppResult.Success(Unit)
    }
}
