package ru.nyxsed.combobreaker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ru.nyxsed.combobreaker.core.database.entity.CardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCardEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckCoachReportEntity
import ru.nyxsed.combobreaker.core.database.entity.DeckEntity
import ru.nyxsed.combobreaker.core.database.entity.FormatMetagameEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchGameEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupAiGenerationEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupCommentEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupEntity
import ru.nyxsed.combobreaker.core.database.entity.MatchupSideboardChangeEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistItemEntity

/**
 * Whole tables, for writing a backup file and for adding its content. Nothing here changes or
 * removes a row that exists, except that a card gets data it did not have.
 */
@Dao
interface BackupDao {

    @Query("SELECT * FROM decks ORDER BY id")
    suspend fun decks(): List<DeckEntity>

    @Query("SELECT * FROM deck_cards ORDER BY deck_id, board, card_id")
    suspend fun deckCards(): List<DeckCardEntity>

    @Query("SELECT * FROM matchups ORDER BY deck_id, id")
    suspend fun matchups(): List<MatchupEntity>

    @Query("SELECT * FROM matchup_sideboard_changes ORDER BY matchup_id, id")
    suspend fun sideboardChanges(): List<MatchupSideboardChangeEntity>

    @Query("SELECT * FROM matchup_ai_generations ORDER BY matchup_id, id")
    suspend fun matchupAiGenerations(): List<MatchupAiGenerationEntity>

    @Query("SELECT * FROM matchup_comments ORDER BY matchup_id, created_at, id")
    suspend fun matchupComments(): List<MatchupCommentEntity>

    @Query("SELECT * FROM match_games ORDER BY matchup_id, played_at, id")
    suspend fun matchGames(): List<MatchGameEntity>

    @Insert
    suspend fun insertMatchGames(games: List<MatchGameEntity>)

    @Query("SELECT * FROM deck_coach_reports ORDER BY deck_id, id")
    suspend fun coachReports(): List<DeckCoachReportEntity>

    @Query("SELECT * FROM format_metagames ORDER BY format")
    suspend fun metagames(): List<FormatMetagameEntity>

    @Insert
    suspend fun insertMetagames(metagames: List<FormatMetagameEntity>)

    @Query("SELECT * FROM wishlist_items ORDER BY id")
    suspend fun wishlist(): List<WishlistItemEntity>

    /** A card whose name is already in the list is left as it is: the list on the device wins. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertWishlist(items: List<WishlistItemEntity>)

    @Query("SELECT * FROM cards ORDER BY id")
    suspend fun cards(): List<CardEntity>

    /** Fills only what the stored card does not know: data already there wins over the file. */
    @Query(
        """
        UPDATE cards SET
            oracle_id = COALESCE(oracle_id, :oracleId),
            source_key = COALESCE(source_key, :sourceKey),
            mana_cost = COALESCE(mana_cost, :manaCost),
            mana_value = COALESCE(mana_value, :manaValue),
            type_line = COALESCE(type_line, :typeLine),
            oracle_text = COALESCE(oracle_text, :oracleText),
            colors = COALESCE(NULLIF(colors, ''), :colors),
            color_identity = COALESCE(NULLIF(color_identity, ''), :colorIdentity),
            layout = COALESCE(layout, :layout),
            power = COALESCE(power, :power),
            toughness = COALESCE(toughness, :toughness)
        WHERE id = :cardId
        """,
    )
    suspend fun fillCardData(
        cardId: Long,
        oracleId: String?,
        sourceKey: String?,
        manaCost: String?,
        manaValue: Double?,
        typeLine: String?,
        oracleText: String?,
        colors: String,
        colorIdentity: String,
        layout: String?,
        power: String?,
        toughness: String?,
    )

    @Insert
    suspend fun insertSideboardChanges(changes: List<MatchupSideboardChangeEntity>)

    @Insert
    suspend fun insertDeckCards(cards: List<DeckCardEntity>)

    @Insert
    suspend fun insertMatchupAiGenerations(generations: List<MatchupAiGenerationEntity>)

    @Insert
    suspend fun insertMatchupComments(comments: List<MatchupCommentEntity>)
}
