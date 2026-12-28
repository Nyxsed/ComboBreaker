package ru.nyxsed.combobreaker.feature.backup.data

import android.database.SQLException
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.nyxsed.combobreaker.core.database.ComboBreakerDatabase
import ru.nyxsed.combobreaker.core.database.entity.CardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCoachReportEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckSourceEmbedded
import ru.nyxsed.combobreaker.core.database.entity.FormatMetagameEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchGameEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupAiGenerationEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupCommentEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupSideboardChangeEntity
import ru.nyxsed.combobreaker.core.database.entity.PrintingEmbedded
import ru.nyxsed.combobreaker.core.database.entity.WishlistItemEntity
import ru.nyxsed.combobreaker.core.model.Card
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.domain.matchup.formatSeenCards
import ru.nyxsed.combobreaker.core.domain.matchup.parseSeenCards
import ru.nyxsed.combobreaker.core.model.DeckCard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupContents
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupPreview
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupProblem
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult
import ru.nyxsed.combobreaker.feature.backup.domain.model.CreatedBackup
import ru.nyxsed.combobreaker.feature.backup.domain.model.DuplicateDecks
import ru.nyxsed.combobreaker.feature.backup.domain.model.ImportReport
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupRepository
import ru.nyxsed.combobreaker.feature.sideboardassistant.domain.usecase.DeckSnapshotFactory
import java.time.Clock
import java.time.Instant
import javax.inject.Inject

/**
 * Backups of the local database. Cached combo searches are left out: they can be asked for
 * again. API keys and app settings are not in the database at all.
 */
class RoomBackupRepository @Inject constructor(
    private val db: ComboBreakerDatabase,
    private val clock: Clock,
) : BackupRepository {

    private val dao = db.backupDao()
    private val deckDao = db.deckDao()
    private val cardDao = db.cardDao()
    private val matchupDao = db.matchupDao()

    /** Where files are turned into text and back; the database has threads of its own. */
    private val work: CoroutineDispatcher = Dispatchers.Default

    override suspend fun create(): BackupResult<CreatedBackup> = guarded {
        // One transaction: all parts of the file are from the same moment.
        val file = db.withTransaction { readLibrary() }
        BackupResult.Success(CreatedBackup(withContext(work) { BackupFormat.write(file) }, file.contents()))
    }

    override suspend fun preview(text: String): BackupResult<BackupPreview> = guarded {
        when (val read = withContext(work) { BackupFormat.read(text) }) {
            is BackupResult.Failure -> read
            is BackupResult.Success -> {
                val file = read.value
                val library = db.withTransaction { readLibrary() }
                BackupResult.Success(
                    BackupPreview(file.createdAt, file.contents(), duplicates(file, library).size),
                )
            }
        }
    }

    override suspend fun import(text: String, duplicates: DuplicateDecks): BackupResult<ImportReport> = guarded {
        when (val read = withContext(work) { BackupFormat.read(text) }) {
            is BackupResult.Failure -> read
            is BackupResult.Success -> BackupResult.Success(db.withTransaction { add(read.value, duplicates) })
        }
    }

    private suspend fun <T> guarded(block: suspend () -> BackupResult<T>): BackupResult<T> = try {
        block()
    } catch (_: SQLException) {
        BackupResult.Failure(BackupProblem.Storage)
    }

    // --- Writing --------------------------------------------------------------------------------

    private suspend fun readLibrary(): BackupFile {
        val deckCards = dao.deckCards().groupBy { it.deckId }
        val matchups = dao.matchups().groupBy { it.deckId }
        val changes = dao.sideboardChanges().groupBy { it.matchupId }
        val ai = dao.matchupAiGenerations().groupBy { it.matchupId }
        val comments = dao.matchupComments().groupBy { it.matchupId }
        val games = dao.matchGames().groupBy { it.matchupId }
        val analyses = dao.coachReports().groupBy { it.deckId }
        val decks = dao.decks().map { deck ->
            BackupDeck(
                id = deck.id,
                name = deck.name,
                format = deck.format,
                description = deck.description,
                notes = deck.notes,
                faceCardId = deck.faceCardId,
                secondFaceCardId = deck.secondFaceCardId,
                source = BackupSource(
                    deck.source.type,
                    deck.source.externalUrl,
                    deck.source.externalId,
                    deck.source.author,
                    deck.source.externalUpdatedAt?.toEpochMilli(),
                    deck.source.lastSyncedAt?.toEpochMilli(),
                ),
                createdAt = deck.createdAt.toEpochMilli(),
                updatedAt = deck.updatedAt.toEpochMilli(),
                cards = deckCards[deck.id].orEmpty().map { it.toBackup() },
                matchups = matchups[deck.id].orEmpty().map { matchup ->
                    val generations = ai[matchup.id].orEmpty()
                    val active = generations.firstOrNull { it.isActive }
                    BackupMatchup(
                        opponentName = matchup.opponentName,
                        format = matchup.format,
                        notes = matchup.notes,
                        notesOnTheDraw = matchup.notesOnTheDraw,
                        createdAt = matchup.createdAt.toEpochMilli(),
                        updatedAt = matchup.updatedAt.toEpochMilli(),
                        changes = changes[matchup.id].orEmpty()
                            .map { BackupChange(it.cardId, it.action, it.quantity, it.playOrder) },
                        ai = active?.let { BackupAiInfo(it.deckFingerprint, it.generatedAt, it.payload) },
                        aiVersions = generations.map {
                            BackupAiVersion(it.deckFingerprint, it.generatedAt, it.isActive, it.payload)
                        },
                        comments = comments[matchup.id].orEmpty().map { BackupComment(it.text, it.createdAt) },
                        games = games[matchup.id].orEmpty().map { game ->
                            BackupGame(
                                gameNumber = game.gameNumber,
                                result = GameResult.valueOf(game.result),
                                playOrder = PlayOrder.valueOf(game.playOrder),
                                seenCards = parseSeenCards(game.seenCards),
                                playedAt = game.playedAt,
                            )
                        },
                    )
                },
                analyses = analyses[deck.id].orEmpty()
                    .map { BackupAnalysis(it.deckFingerprint, it.createdAt, it.payload) },
            )
        }
        // Only the cards the file speaks of, including those that old analyses mention.
        val used = decks.flatMapTo(mutableSetOf()) { it.mentionedCards() }
        val cards = dao.cards().filter { it.id in used }.map { it.toBackup() }
        val metagames = dao.metagames().map { BackupMetagame(it.format, it.text, it.updatedAt) }
        val wishlist = dao.wishlist().map { BackupWishlistItem(it.cardName, it.quantity, it.printing) }
        return BackupFile(
            createdAt = clock.millis(),
            cards = cards,
            decks = decks,
            metagames = metagames,
            wishlist = wishlist,
        )
    }

    private fun BackupDeck.mentionedCards(): List<Long> =
        cards.map { it.cardId } +
            listOfNotNull(faceCardId, secondFaceCardId) +
            matchups.flatMap { matchup ->
                matchup.changes.map { it.cardId } +
                    matchup.ai?.let { StoredPayloads.cardIds(it.payload) }.orEmpty() +
                    matchup.aiVersions.flatMap { StoredPayloads.cardIds(it.payload) }
            } +
            analyses.flatMap { StoredPayloads.cardIds(it.payload) }

    private fun DeckCardEntity.toBackup() = BackupDeckCard(
        cardId, board, quantity, printing.sourceCardId, printing.printingId, printing.setCode,
        printing.setName, printing.collectorNumber, printing.rarity, printing.finish, printing.flavorText,
        isProtected,
    )

    private fun CardEntity.toBackup() = BackupCard(
        id, name, oracleId, sourceKey, manaCost, manaValue, typeLine, oracleText, colors,
        colorIdentity, layout, power, toughness,
    )

    // --- Adding ---------------------------------------------------------------------------------

    /**
     * The ids of the decks of [file] that [library] seems to have: the same deck of the same
     * service, or without one the same name, format and cards.
     */
    private fun duplicates(file: BackupFile, library: BackupFile): Set<Long> {
        fun keys(source: BackupFile): List<Pair<Long, Any>> {
            val names = source.cards.associate { it.id to it.name.trim().lowercase() }
            return source.decks.map { deck ->
                val external = deck.source.externalId
                val key: Any = if (external != null) {
                    deck.source.type to external
                } else {
                    Triple(
                        deck.name.trim().lowercase(),
                        deck.format,
                        deck.cards.map { Triple(names[it.cardId], it.board, it.quantity) }.toSet(),
                    )
                }
                deck.id to key
            }
        }
        val existing = keys(library).map { it.second }.toSet()
        return keys(file).filter { it.second in existing }.map { it.first }.toSet()
    }

    /** Must be called inside a transaction. */
    private suspend fun add(file: BackupFile, choice: DuplicateDecks): ImportReport {
        val library = readLibrary()
        val skipped = if (choice == DuplicateDecks.SKIP) duplicates(file, library) else emptySet()
        val decks = file.decks.filterNot { it.id in skipped }
        val needed = decks.flatMapTo(mutableSetOf()) { it.mentionedCards() }
        val cardIds = file.cards.filter { it.id in needed }.associate { it.id to cardId(it) }

        decks.forEach { deck ->
            val deckId = deckDao.insert(deck.toEntity(cardIds))
            dao.insertDeckCards(deck.cards.map { it.toEntity(deckId, cardIds.getValue(it.cardId)) })
            // The version of a deck depends on the ids of its cards, which are new here.
            val versions = fingerprint(deck.format, deck.cards) { it } to
                fingerprint(deck.format, deck.cards, cardIds::getValue)
            deck.matchups.forEach { addMatchup(it, deckId, cardIds, versions) }
            deck.analyses.forEach { analysis ->
                db.deckCoachDao().insert(
                    DeckCoachReportEntity(
                        deckId = deckId,
                        deckFingerprint = analysis.deckFingerprint.mapped(versions),
                        createdAt = analysis.createdAt,
                        payload = StoredPayloads.remap(analysis.payload, cardIds, deckId, versions),
                    ),
                )
            }
        }
        // The library's own metagame of a format wins over the file's.
        val known = library.metagames.mapTo(mutableSetOf()) { it.format }
        val metagames = file.metagames.filterNot { it.format in known }
        dao.insertMetagames(metagames.map { FormatMetagameEntity(it.format, it.text, it.updatedAt) })
        // A card that is already in the wish list keeps its own number of copies.
        val listed = library.wishlist.mapTo(mutableSetOf()) { it.name.trim().lowercase() }
        val wishlist = file.wishlist.filterNot { it.name.trim().lowercase() in listed }
        dao.insertWishlist(wishlist.map { WishlistItemEntity(cardName = it.name.trim(), quantity = it.quantity, printing = it.printing) })
        return ImportReport(
            added = BackupContents(
                decks = decks.size,
                matchups = decks.sumOf { it.matchups.size },
                analyses = decks.sumOf { it.analyses.size },
                metagames = metagames.size,
                wishlist = wishlist.size,
                games = decks.sumOf { deck -> deck.matchups.sumOf { matchup -> matchup.games.size } },
            ),
            skippedDecks = skipped.size,
            skippedMetagames = file.metagames.size - metagames.size,
            skippedWishlist = file.wishlist.size - wishlist.size,
        )
    }

    private suspend fun addMatchup(
        matchup: BackupMatchup,
        deckId: Long,
        cardIds: Map<Long, Long>,
        versions: Pair<String, String>,
    ) {
        val matchupId = matchupDao.insert(
            MatchupEntity(
                deckId = deckId,
                opponentName = matchup.opponentName,
                format = matchup.format,
                notes = matchup.notes,
                notesOnTheDraw = matchup.notesOnTheDraw,
                createdAt = Instant.ofEpochMilli(matchup.createdAt),
                updatedAt = Instant.ofEpochMilli(matchup.updatedAt),
            ),
        )
        dao.insertSideboardChanges(
            matchup.changes.map {
                MatchupSideboardChangeEntity(
                    matchupId = matchupId,
                    cardId = cardIds.getValue(it.cardId),
                    action = it.action,
                    quantity = it.quantity,
                    playOrder = it.playOrder,
                )
            },
        )
        dao.insertMatchupComments(
            matchup.comments.map {
                MatchupCommentEntity(matchupId = matchupId, text = it.text, createdAt = it.createdAt)
            },
        )
        dao.insertMatchGames(
            matchup.games.map {
                MatchGameEntity(
                    deckId = deckId,
                    matchupId = matchupId,
                    gameNumber = it.gameNumber,
                    result = it.result.name,
                    playOrder = it.playOrder.name,
                    seenCards = formatSeenCards(parseSeenCards(it.seenCards.joinToString("\n"))),
                    playedAt = it.playedAt,
                )
            },
        )
        val generations = matchup.aiVersions.ifEmpty {
            listOfNotNull(
                matchup.ai?.let { BackupAiVersion(it.deckFingerprint, it.generatedAt, isActive = true, payload = it.payload) },
            )
        }
        if (generations.isNotEmpty()) {
            val active = generations.indexOfLast { it.isActive }.takeIf { it >= 0 } ?: generations.lastIndex
            dao.insertMatchupAiGenerations(
                generations.mapIndexed { index, generation ->
                    MatchupAiGenerationEntity(
                        matchupId = matchupId,
                        deckFingerprint = generation.deckFingerprint.mapped(versions),
                        generatedAt = generation.generatedAt,
                        isActive = index == active,
                        payload = StoredPayloads.remap(generation.payload, cardIds, deckId, versions),
                    )
                },
            )
        }
    }

    /** The card of this name, created if there is none. */
    private suspend fun cardId(card: BackupCard): Long {
        val name = card.name.trim()
        val id = cardDao.getByName(name)?.id
            ?: cardDao.insertOrIgnore(CardEntity(name = name)).takeIf { it > 0 }
            ?: checkNotNull(cardDao.getByName(name)).id
        dao.fillCardData(
            id, card.oracleId, card.sourceKey, card.manaCost, card.manaValue, card.typeLine,
            card.oracleText, card.colors, card.colorIdentity, card.layout, card.power, card.toughness,
        )
        return id
    }

    private fun String.mapped(versions: Pair<String, String>) = if (this == versions.first) versions.second else this

    private fun fingerprint(format: DeckFormat, cards: List<BackupDeckCard>, id: (Long) -> Long): String =
        DeckSnapshotFactory.fingerprint(
            format,
            cards.map { DeckCard(Card(id(it.cardId), ""), it.quantity, it.board) },
        )

    private fun BackupDeck.toEntity(cardIds: Map<Long, Long>) = DeckEntity(
        name = name,
        format = format,
        description = description,
        notes = notes,
        faceCardId = faceCardId?.let(cardIds::getValue),
        secondFaceCardId = secondFaceCardId?.let(cardIds::getValue),
        source = DeckSourceEmbedded(
            source.type,
            source.externalUrl,
            source.externalId,
            source.author,
            source.externalUpdatedAt?.let(Instant::ofEpochMilli),
            source.lastSyncedAt?.let(Instant::ofEpochMilli),
        ),
        createdAt = Instant.ofEpochMilli(createdAt),
        updatedAt = Instant.ofEpochMilli(updatedAt),
    )

    private fun BackupDeckCard.toEntity(deckId: Long, newCardId: Long) = DeckCardEntity(
        deckId = deckId,
        cardId = newCardId,
        board = board,
        quantity = quantity,
        isProtected = isProtected,
        printing = PrintingEmbedded(
            sourceCardId, printingId, setCode, setName, collectorNumber, rarity, finish, flavorText,
        ),
    )
}
