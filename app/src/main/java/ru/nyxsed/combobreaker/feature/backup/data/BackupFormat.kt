package ru.nyxsed.combobreaker.feature.backup.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import ru.nyxsed.combobreaker.core.model.CardFinish
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.core.model.GameResult
import ru.nyxsed.combobreaker.core.model.PlayOrder
import ru.nyxsed.combobreaker.core.model.SideboardAction
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupContents
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupProblem
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult

/*
 * The format of a backup file. It is separate from the database, so that the database can change
 * while old files stay readable: only add fields with defaults, and raise VERSION when an old
 * app could no longer read a new file correctly. Card ids are those of the device that wrote the
 * file; they only connect the parts of the file.
 */

@Serializable
data class BackupFile(
    val format: String = BackupFormat.NAME,
    val version: Int = BackupFormat.VERSION,
    val createdAt: Long,
    val cards: List<BackupCard>,
    val decks: List<BackupDeck>,
    /** Local metagames of formats; absent in files written before them. */
    val metagames: List<BackupMetagame> = emptyList(),
    /** Cards the user wants to buy; absent in files written before them. */
    val wishlist: List<BackupWishlistItem> = emptyList(),
) {
    fun contents() = BackupContents(
        decks = decks.size,
        matchups = decks.sumOf { it.matchups.size },
        analyses = decks.sumOf { it.analyses.size },
        metagames = metagames.size,
        wishlist = wishlist.size,
        games = decks.sumOf { deck -> deck.matchups.sumOf { it.games.size } },
    )
}

@Serializable
data class BackupMetagame(val format: DeckFormat, val text: String, val updatedAt: Long)

/** A card of the wish list: the exact name, how many copies are needed and the printing, if chosen. */
@Serializable
data class BackupWishlistItem(val name: String, val quantity: Int, val printing: String? = null)

@Serializable
data class BackupCard(
    val id: Long,
    val name: String,
    val oracleId: String? = null,
    val sourceKey: String? = null,
    val manaCost: String? = null,
    val manaValue: Double? = null,
    val typeLine: String? = null,
    val oracleText: String? = null,
    val colors: String = "",
    val colorIdentity: String = "",
    val layout: String? = null,
    val power: String? = null,
    val toughness: String? = null,
)

@Serializable
data class BackupDeck(
    /** The id on the device that wrote the file; stored analyses mention it. */
    val id: Long,
    val name: String,
    val format: DeckFormat,
    val description: String? = null,
    val notes: String? = null,
    val faceCardId: Long? = null,
    val secondFaceCardId: Long? = null,
    val source: BackupSource,
    val createdAt: Long,
    val updatedAt: Long,
    val cards: List<BackupDeckCard> = emptyList(),
    val matchups: List<BackupMatchup> = emptyList(),
    val analyses: List<BackupAnalysis> = emptyList(),
)

@Serializable
data class BackupSource(
    val type: DeckSourceType,
    val externalUrl: String? = null,
    val externalId: String? = null,
    val author: String? = null,
    val externalUpdatedAt: Long? = null,
    val lastSyncedAt: Long? = null,
)

@Serializable
data class BackupDeckCard(
    val cardId: Long,
    val board: DeckBoard,
    val quantity: Int,
    val sourceCardId: String? = null,
    val printingId: String? = null,
    val setCode: String? = null,
    val setName: String? = null,
    val collectorNumber: String? = null,
    val rarity: String? = null,
    val finish: CardFinish? = null,
    val flavorText: String? = null,
    /** The card must stay in the main deck: sideboard plans never take it out. */
    val isProtected: Boolean = false,
)

@Serializable
data class BackupMatchup(
    val opponentName: String,
    val format: DeckFormat,
    /** Advice on the play. */
    val notes: String? = null,
    /** Advice on the draw; added in version 2. */
    val notesOnTheDraw: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val changes: List<BackupChange> = emptyList(),
    /** The active AI generation, kept for older app versions. */
    val ai: BackupAiInfo? = null,
    /** All AI generations of the matchup, including the active one; absent before versions. */
    val aiVersions: List<BackupAiVersion> = emptyList(),
    /** Comments about played matches; absent in files written before them. */
    val comments: List<BackupComment> = emptyList(),
    /** Recorded games of the matchup; absent in files written before them. */
    val games: List<BackupGame> = emptyList(),
)

@Serializable
data class BackupComment(val text: String, val createdAt: Long)

@Serializable
data class BackupGame(
    val gameNumber: Int,
    val result: GameResult,
    val playOrder: PlayOrder,
    val seenCards: List<String> = emptyList(),
    val playedAt: Long,
)

@Serializable
data class BackupChange(
    val cardId: Long,
    val action: SideboardAction,
    val quantity: Int,
    /** Added in version 2; version 1 had one plan, see [BackupFormat.read]. */
    val playOrder: PlayOrder = PlayOrder.ON_THE_PLAY,
)

/** @param payload the stored JSON, as it is. */
@Serializable
data class BackupAiInfo(val deckFingerprint: String, val generatedAt: Long, val payload: String)

/** One AI generation of a matchup; @see BackupAiInfo. */
@Serializable
data class BackupAiVersion(
    val deckFingerprint: String,
    val generatedAt: Long,
    val isActive: Boolean = false,
    val payload: String,
)

@Serializable
data class BackupAnalysis(val deckFingerprint: String, val createdAt: Long, val payload: String)

object BackupFormat {
    const val NAME = "combobreaker-backup"
    /** 2: a plan and advice for each play order. */
    const val VERSION = 2

    private const val REMOVED_BOARD = "MAYBEBOARD"

    /** Some editors put it at the start of a file they save. */
    private val BYTE_ORDER_MARK = 0xFEFF.toChar().toString()

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
    }

    fun write(file: BackupFile): String = json.encodeToString(BackupFile.serializer(), file)

    /** Reads and checks a file: what it returns can be imported without further surprises. */
    fun read(text: String): BackupResult<BackupFile> = try {
        // The header first: a newer file may not fit the classes of this version at all.
        val root = json.parseToJsonElement(text.removePrefix(BYTE_ORDER_MARK)) as? JsonObject
        val name = (root?.get("format") as? JsonPrimitive)?.contentOrNull
        val version = (root?.get("version") as? JsonPrimitive)?.intOrNull
        when {
            root == null || name != NAME || version == null -> failure(BackupProblem.NotABackup)
            version > VERSION -> failure(BackupProblem.NewerVersion(version))
            else -> {
                val file = json.decodeFromJsonElement(BackupFile.serializer(), root.withoutMaybeboard()).upgraded()
                if (isConsistent(file)) BackupResult.Success(file) else failure(BackupProblem.Damaged)
            }
        }
    } catch (_: SerializationException) {
        // Text that is not JSON at all is some other file; JSON of the wrong shape is damaged.
        failure(if (text.contains("\"$NAME\"")) BackupProblem.Damaged else BackupProblem.NotABackup)
    } catch (_: IllegalArgumentException) {
        failure(BackupProblem.Damaged)
    }

    /**
     * Files written while decks had a maybeboard hold its cards. The section is gone, so its
     * entries are dropped before the file is read; anything of another shape is left to the reader.
     */
    private fun JsonObject.withoutMaybeboard(): JsonObject {
        fun isKept(card: JsonElement) =
            ((card as? JsonObject)?.get("board") as? JsonPrimitive)?.contentOrNull != REMOVED_BOARD

        fun deck(deck: JsonElement): JsonElement {
            val cards = (deck as? JsonObject)?.get("cards") as? JsonArray ?: return deck
            return JsonObject(deck + ("cards" to JsonArray(cards.filter(::isKept))))
        }

        val decks = get("decks") as? JsonArray ?: return this
        return JsonObject(this + ("decks" to JsonArray(decks.map(::deck))))
    }

    /**
     * A file of version 1 had one plan per matchup: like the database migration, it serves both play
     * orders, and its advice is the advice on the draw too.
     */
    private fun BackupFile.upgraded(): BackupFile {
        if (version >= 2) return this
        return copy(
            decks = decks.map { deck ->
                deck.copy(
                    matchups = deck.matchups.map { matchup ->
                        matchup.copy(
                            notesOnTheDraw = matchup.notes,
                            changes = PlayOrder.entries.flatMap { order ->
                                matchup.changes.map { it.copy(playOrder = order) }
                            },
                        )
                    },
                )
            },
        )
    }

    private fun failure(problem: BackupProblem) = BackupResult.Failure(problem)

    /** Whether the parts fit together and nothing would break the rules of the database. */
    private fun isConsistent(file: BackupFile): Boolean {
        val ids = file.cards.map { it.id }.toSet()
        if (ids.size != file.cards.size) return false
        if (file.cards.any { it.name.isBlank() }) return false
        if (file.cards.map { it.name.trim().lowercase() }.toSet().size != file.cards.size) return false
        if (file.metagames.any { it.text.isBlank() }) return false
        if (file.metagames.map { it.format }.toSet().size != file.metagames.size) return false
        if (file.wishlist.any { it.name.isBlank() || it.quantity <= 0 }) return false
        if (file.wishlist.map { it.name.trim().lowercase() }.toSet().size != file.wishlist.size) return false
        return file.decks.all { deck ->
            deck.name.isNotBlank() &&
                listOfNotNull(deck.faceCardId, deck.secondFaceCardId).all { it in ids } &&
                deck.cards.all { it.cardId in ids && it.quantity > 0 } &&
                deck.cards.map { it.cardId to it.board }.toSet().size == deck.cards.size &&
                deck.matchups.all { matchup ->
                    matchup.opponentName.isNotBlank() &&
                        matchup.comments.all { it.text.isNotBlank() } &&
                        matchup.games.all { game ->
                            game.gameNumber in 1..3 && game.seenCards.all { it.isNotBlank() }
                        } &&
                        matchup.changes.all { it.cardId in ids && it.quantity > 0 } &&
                        matchup.changes.map { Triple(it.playOrder, it.cardId, it.action) }.toSet().size ==
                            matchup.changes.size &&
                        matchup.aiVersions.count { it.isActive } <= 1 && matchup.aiVersions.all { it.payload.isNotBlank() }
                }
        }
    }
}
