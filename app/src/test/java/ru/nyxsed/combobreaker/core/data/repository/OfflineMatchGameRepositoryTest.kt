package ru.nyxsed.combobreaker.core.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckSourceEmbedded
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.domain.error.AppError
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.testutil.TestData

/** The game log of matchups in the local Room database. */
@RunWith(RobolectricTestRunner::class)
class OfflineMatchGameRepositoryTest {

    private lateinit var db: ComboBreakerDatabase
    private lateinit var games: OfflineMatchGameRepository
    private var deckId: Long = 0
    private var matchupId: Long = 0

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ComboBreakerDatabase::class.java,
        ).allowMainThreadQueries().build()
        games = OfflineMatchGameRepository(db, TestData.CLOCK)
        deckId = db.deckDao().insert(
            DeckEntity(
                name = "Deck",
                format = DeckFormat.MODERN,
                source = DeckSourceEmbedded(DeckSourceType.TEXT),
                createdAt = TestData.NOW,
                updatedAt = TestData.NOW,
            ),
        )
        matchupId = db.matchupDao().insert(
            MatchupEntity(
                deckId = deckId,
                opponentName = "Tron",
                format = DeckFormat.MODERN,
                createdAt = TestData.NOW,
                updatedAt = TestData.NOW,
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `a game is saved and comes back newest first`() = runBlocking {
        assertTrue(games.addGame(deckId, matchupId, 1, GameResult.WIN, PlayOrder.ON_THE_PLAY, emptyList()) is AppResult.Success)
        assertTrue(
            games.addGame(
                deckId,
                matchupId,
                2,
                GameResult.LOSS,
                PlayOrder.ON_THE_DRAW,
                listOf("Relic of Progenitus", "Bojuka Bog"),
            ) is AppResult.Success,
        )

        val list = games.observeGames(matchupId).first()
        assertEquals(2, list.size)
        assertEquals(2, list.first().gameNumber)
        assertEquals(GameResult.LOSS, list.first().result)
        assertEquals(PlayOrder.ON_THE_DRAW, list.first().playOrder)
        assertEquals(listOf("Relic of Progenitus", "Bojuka Bog"), list.first().seenCards)
        assertEquals(GameResult.WIN, list.last().result)
    }

    @Test
    fun `seen cards of the second games are returned without duplicates`() = runBlocking {
        games.addGame(deckId, matchupId, 1, GameResult.WIN, PlayOrder.ON_THE_PLAY, listOf("Relic of Progenitus"))
        games.addGame(deckId, matchupId, 2, GameResult.LOSS, PlayOrder.ON_THE_DRAW, listOf("Relic of Progenitus"))
        games.addGame(deckId, matchupId, 2, GameResult.WIN, PlayOrder.ON_THE_PLAY, listOf("Bojuka Bog", "Relic of Progenitus"))

        assertEquals(
            listOf("Bojuka Bog", "Relic of Progenitus"),
            (games.seenCardsInGame2(matchupId) as AppResult.Success).data,
        )
    }

    @Test
    fun `game number and matchup are checked before saving`() = runBlocking {
        assertEquals(
            AppResult.Failure(AppError.InvalidData),
            games.addGame(deckId, matchupId, 4, GameResult.WIN, PlayOrder.ON_THE_PLAY, emptyList()),
        )
        assertEquals(
            AppResult.Failure(AppError.NotFound),
            games.addGame(deckId, matchupId + 100, 1, GameResult.WIN, PlayOrder.ON_THE_PLAY, emptyList()),
        )
        assertEquals(
            AppResult.Failure(AppError.NotFound),
            games.addGame(deckId + 100, matchupId, 1, GameResult.WIN, PlayOrder.ON_THE_PLAY, emptyList()),
        )
        assertTrue(games.observeGames(matchupId).first().isEmpty())
    }

    @Test
    fun `a game can be deleted and the log goes with its matchup`() = runBlocking {
        games.addGame(deckId, matchupId, 1, GameResult.WIN, PlayOrder.ON_THE_PLAY, emptyList())
        val id = games.observeGames(matchupId).first().single().id
        assertTrue(games.deleteGame(id) is AppResult.Success)
        assertEquals(AppResult.Failure(AppError.NotFound), games.deleteGame(id))
        assertTrue(games.observeGames(matchupId).first().isEmpty())

        games.addGame(deckId, matchupId, 1, GameResult.WIN, PlayOrder.ON_THE_PLAY, emptyList())
        db.matchupDao().delete(matchupId)
        assertTrue(games.observeGames(matchupId).first().isEmpty())
        assertEquals(0, db.matchGameDao().seenCardsInGame2(matchupId).size)
        Unit
    }
}
