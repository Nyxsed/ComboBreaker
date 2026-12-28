package ru.nyxsed.combobreaker.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import ru.nyxsed.combobreaker.core.database.dao.BackupDao
import ru.nyxsed.combobreaker.core.database.dao.CardDao
import ru.nyxsed.combobreaker.core.database.dao.CardPriceDao
import ru.nyxsed.combobreaker.core.database.dao.ComboDao
import ru.nyxsed.combobreaker.core.database.dao.DeckCardDao
import ru.nyxsed.combobreaker.core.database.dao.DeckCoachDao
import ru.nyxsed.combobreaker.core.database.dao.DeckDao
import ru.nyxsed.combobreaker.core.database.dao.MatchGameDao
import ru.nyxsed.combobreaker.core.database.dao.MatchupAiGenerationDao
import ru.nyxsed.combobreaker.core.database.dao.MatchupCommentDao
import ru.nyxsed.combobreaker.core.database.dao.MatchupDao
import ru.nyxsed.combobreaker.core.database.dao.MetagameDao
import ru.nyxsed.combobreaker.core.database.dao.WishlistDao
import ru.nyxsed.combobreaker.core.database.dao.WishlistSeenAuctionDao
import ru.nyxsed.combobreaker.core.database.entity.CardEntity
import ru.nyxsed.combobreaker.core.database.entity.CardPriceRangeEntity
import ru.nyxsed.combobreaker.core.database.entity.CardRulingEntity
import ru.nyxsed.combobreaker.core.database.entity.ComboMatchEntity
import ru.nyxsed.combobreaker.core.database.entity.ComboSearchEntity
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
import ru.nyxsed.combobreaker.core.database.entity.WishlistPriceHistoryEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistSeenAuctionEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistSourceEntity
import ru.nyxsed.combobreaker.core.database.entity.WishlistSourceItemEntity

/**
 * Local database with all user data.
 *
 * Schema changes: bump [version], let Room export the new schema to `app/schemas`, add an
 * `@AutoMigration` (simple additions) or a manual migration to [DatabaseMigrations.ALL],
 * and cover it with a test in `DatabaseMigrationTest`.
 * Destructive migration is deliberately not enabled — user data must survive app updates.
 */
@Database(
    entities = [
        DeckEntity::class,
        CardEntity::class,
        DeckCardEntity::class,
        MatchupEntity::class,
        MatchupSideboardChangeEntity::class,
        ComboSearchEntity::class,
        ComboMatchEntity::class,
        MatchupAiGenerationEntity::class,
        DeckCoachReportEntity::class,
        MatchupCommentEntity::class,
        FormatMetagameEntity::class,
        CardRulingEntity::class,
        WishlistItemEntity::class,
        WishlistSourceEntity::class,
        WishlistSourceItemEntity::class,
        CardPriceRangeEntity::class,
        MatchGameEntity::class,
        WishlistPriceHistoryEntity::class,
        WishlistSeenAuctionEntity::class,
    ],
    version = 28,
    exportSchema = true,
    autoMigrations = [
        // v2: deck notes and active flag, card oracle id, printing identifiers of deck cards.
        AutoMigration(from = 1, to = 2),
        // v3: Moxfield data — deck author and remote update time, card colors/mana value/layout,
        // printing set name, rarity and finish.
        AutoMigration(from = 2, to = 3),
        // v4: matchup format, initialised from the format of the matchup's deck.
        AutoMigration(from = 3, to = 4, spec = MatchupFormatMigration::class),
        // v5: cache of combo searches (new tables only).
        AutoMigration(from = 4, to = 5),
        // v6: printing-independent card identifier of an import source.
        AutoMigration(from = 5, to = 6),
        // v7: face card(s) of a deck. Existing decks get them on the next app start.
        AutoMigration(from = 6, to = 7),
        // v8: how AI-assisted matchups were produced (new table only).
        AutoMigration(from = 7, to = 8),
        // v9: power, toughness and flavor text, shown on the page of a card.
        AutoMigration(from = 8, to = 9),
        // v10: saved analyses of decks (new table only).
        AutoMigration(from = 9, to = 10),
        // v11: a sideboard plan and advice for each play order; existing plans serve both.
        AutoMigration(from = 10, to = 11, spec = PlayOrderMigration::class),
        // v12: comments of the player about played matches (new table only).
        AutoMigration(from = 11, to = 12),
        // v13: local metagames of formats (new table only).
        AutoMigration(from = 12, to = 13),
        // v14: there is no active deck any more; its flag is dropped.
        AutoMigration(from = 13, to = 14, spec = RemoveActiveDeckMigration::class),
        // v16: legality and Scryfall times of cards, and their rulings (v15 is a manual migration).
        AutoMigration(from = 15, to = 16),
        // v17: the wish list of cards to buy (new table only).
        AutoMigration(from = 16, to = 17),
        // v18: the last price ranges read from the shop (new table only).
        AutoMigration(from = 17, to = 18),
        // v19: the printing of a wish list card, kept from a text list.
        AutoMigration(from = 18, to = 19),
        // v20: deck cards that sideboard plans must never take out.
        AutoMigration(from = 19, to = 20),
        // v21: a linked Moxfield wish list and the manual/source origin of a wish list card.
        AutoMigration(from = 20, to = 21),
        // v22: the last read attempt of the linked wish list, so a failure also waits a day.
        AutoMigration(from = 21, to = 22),
        // v23: when and from which shop the saved card prices were received.
        AutoMigration(from = 22, to = 23),
        // v26: the game log of matchups and the price history of wish list cards (new tables only).
        AutoMigration(from = 25, to = 26),
        // v27: cheapest offer of a wish list card and the active auction lots already reported.
        AutoMigration(from = 26, to = 27),
    ],
)
@TypeConverters(InstantConverter::class)
abstract class ComboBreakerDatabase : RoomDatabase() {
    abstract fun deckDao(): DeckDao
    abstract fun cardDao(): CardDao
    abstract fun deckCardDao(): DeckCardDao
    abstract fun matchupDao(): MatchupDao
    abstract fun matchupCommentDao(): MatchupCommentDao
    abstract fun comboDao(): ComboDao
    abstract fun matchupAiGenerationDao(): MatchupAiGenerationDao
    abstract fun deckCoachDao(): DeckCoachDao
    abstract fun backupDao(): BackupDao
    abstract fun metagameDao(): MetagameDao
    abstract fun wishlistDao(): WishlistDao
    abstract fun cardPriceDao(): CardPriceDao
    abstract fun matchGameDao(): MatchGameDao
    abstract fun wishlistSeenAuctionDao(): WishlistSeenAuctionDao

    companion object {
        const val NAME = "combobreaker.db"
    }
}
