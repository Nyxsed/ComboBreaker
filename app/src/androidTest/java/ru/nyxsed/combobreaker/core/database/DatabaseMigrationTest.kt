package ru.nyxsed.combobreaker.core.database

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Migration safety net: every schema version must upgrade to the latest one without data loss.
 * Exported schemas (`app/schemas`) are packaged as androidTest assets.
 */
@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {

    private val testDbName = "migration-test.db"

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ComboBreakerDatabase::class.java,
    )

    @Test
    fun migrate1To2_keepsDataAndAddsDefaults() {
        helper.createDatabase(testDbName, 1).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, description, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Burn', 'MODERN', NULL, 'TEXT', 10, 20)",
            )
            execSQL("INSERT INTO cards (id, name, color_identity) VALUES (1, 'Lightning Bolt', 'R')")
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 1, 'MAIN', 4)")
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, notes, created_at, updated_at) " +
                    "VALUES (1, 1, 'Tron', 'be fast', 10, 10)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 2, true, *DatabaseMigrations.ALL)

        db.query("SELECT name, is_active, notes FROM decks WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("Burn", it.getString(0))
            assertEquals(0, it.getInt(1))
            assertEquals(true, it.isNull(2))
        }
        db.query("SELECT quantity, board, printing_id, set_code FROM deck_cards").use {
            it.moveToFirst()
            assertEquals(4, it.getInt(0))
            assertEquals("MAIN", it.getString(1))
            assertEquals(true, it.isNull(2))
            assertEquals(true, it.isNull(3))
        }
        db.query("SELECT oracle_id FROM cards WHERE id = 1").use {
            it.moveToFirst()
            assertEquals(true, it.isNull(0))
        }
        db.query("SELECT opponent_name FROM matchups WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("Tron", it.getString(0))
        }
    }

    @Test
    fun migrate2To3_keepsDataAndAddsMoxfieldColumns() {
        helper.createDatabase(testDbName, 2).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, description, notes, is_active, source_type, " +
                    "source_external_url, source_external_id, created_at, updated_at) " +
                    "VALUES (1, 'Elves', 'PAUPER', NULL, 'my notes', 1, 'MOXFIELD', 'https://moxfield.com/decks/a', 'a', 10, 20)",
            )
            execSQL("INSERT INTO cards (id, name, oracle_id, color_identity) VALUES (1, 'Llanowar Elves', NULL, 'G')")
            execSQL(
                "INSERT INTO deck_cards (deck_id, card_id, board, quantity, set_code, collector_number) " +
                    "VALUES (1, 1, 'MAIN', 4, 'DOM', '168')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 3, true, *DatabaseMigrations.ALL)

        db.query("SELECT notes, is_active, source_author, source_external_updated_at FROM decks WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("my notes", it.getString(0))
            assertEquals(1, it.getInt(1))
            assertEquals(true, it.isNull(2))
            assertEquals(true, it.isNull(3))
        }
        db.query("SELECT colors, mana_value, layout, color_identity FROM cards WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("", it.getString(0))
            assertEquals(true, it.isNull(1))
            assertEquals(true, it.isNull(2))
            assertEquals("G", it.getString(3))
        }
        db.query("SELECT quantity, set_code, set_name, rarity, finish FROM deck_cards").use {
            it.moveToFirst()
            assertEquals(4, it.getInt(0))
            assertEquals("DOM", it.getString(1))
            assertEquals(true, it.isNull(2))
            assertEquals(true, it.isNull(3))
            assertEquals(true, it.isNull(4))
        }
    }

    @Test
    fun migrate3To4_givesExistingMatchupsTheFormatOfTheirDeck() {
        helper.createDatabase(testDbName, 3).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Pauper deck', 'PAUPER', 0, 'TEXT', 1, 1), (2, 'Modern deck', 'MODERN', 0, 'TEXT', 1, 1)",
            )
            execSQL("INSERT INTO cards (id, name) VALUES (1, 'Pyroblast')")
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, notes, created_at, updated_at) " +
                    "VALUES (1, 1, 'Tron', 'advice', 5, 6), (2, 2, 'Burn', NULL, 5, 6)",
            )
            execSQL(
                "INSERT INTO matchup_sideboard_changes (id, matchup_id, card_id, action, quantity) " +
                    "VALUES (1, 1, 1, 'IN', 3)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 4, true, *DatabaseMigrations.ALL)

        db.query("SELECT format, notes, created_at, updated_at FROM matchups ORDER BY id").use {
            it.moveToFirst()
            assertEquals("PAUPER", it.getString(0))
            assertEquals("advice", it.getString(1))
            assertEquals(5L, it.getLong(2))
            assertEquals(6L, it.getLong(3))
            it.moveToNext()
            assertEquals("MODERN", it.getString(0))
        }
        db.query("SELECT quantity FROM matchup_sideboard_changes WHERE matchup_id = 1").use {
            it.moveToFirst()
            assertEquals(3, it.getInt(0))
        }
    }

    @Test
    fun migrate4To5_addsTheComboCacheAndKeepsData() {
        helper.createDatabase(testDbName, 4).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Deck', 'COMMANDER', 1, 'TEXT', 1, 1)",
            )
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, format, notes, created_at, updated_at) " +
                    "VALUES (1, 1, 'Tron', 'COMMANDER', 'advice', 5, 6)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 5, true, *DatabaseMigrations.ALL)

        db.query("SELECT d.name, m.notes FROM decks d JOIN matchups m ON m.deck_id = d.id").use {
            it.moveToFirst()
            assertEquals("Deck", it.getString(0))
            assertEquals("advice", it.getString(1))
        }
        db.query("SELECT COUNT(*) FROM combo_searches").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate5To6_addsTheSourceKeyAndKeepsCards() {
        helper.createDatabase(testDbName, 5).apply {
            execSQL("INSERT INTO cards (id, name, oracle_id, colors, color_identity) VALUES (1, 'Opt', 'o1', '', 'U')")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 6, true, *DatabaseMigrations.ALL)

        db.query("SELECT name, oracle_id, source_key FROM cards WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("Opt", it.getString(0))
            assertEquals("o1", it.getString(1))
            assertEquals(true, it.isNull(2))
        }
    }

    @Test
    fun migrate6To7_addsDeckFacesAndKeepsDecksWithTheirMatchupsAndCombos() {
        helper.createDatabase(testDbName, 6).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, notes, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Elves', 'PAUPER', 'my notes', 1, 'MOXFIELD', 10, 20)",
            )
            execSQL(
                "INSERT INTO cards (id, name, source_key, colors, color_identity) " +
                    "VALUES (1, 'Llanowar Elves', 'moxfield:k', '', 'G')",
            )
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 1, 'MAIN', 4)")
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, format, notes, created_at, updated_at) " +
                    "VALUES (1, 1, 'Tron', 'PAUPER', 'advice', 5, 6)",
            )
            execSQL(
                "INSERT INTO matchup_sideboard_changes (id, matchup_id, card_id, action, quantity) " +
                    "VALUES (1, 1, 1, 'OUT', 2)",
            )
            execSQL(
                "INSERT INTO combo_searches (deck_id, provider, format_version, deck_fingerprint, " +
                    "fetched_at, is_complete, total_available) VALUES (1, 'Spellbook', 1, 'f', 1, 1, 1)",
            )
            execSQL(
                "INSERT INTO combo_matches (deck_id, position, combo_id, category, payload) " +
                    "VALUES (1, 0, 'c', 'INCLUDED', '{}')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 7, true, *DatabaseMigrations.ALL)

        db.query("SELECT name, notes, is_active, updated_at, face_card_id, second_face_card_id FROM decks").use {
            it.moveToFirst()
            assertEquals("Elves", it.getString(0))
            assertEquals("my notes", it.getString(1))
            assertEquals(1, it.getInt(2))
            assertEquals(20L, it.getLong(3))
            assertEquals(true, it.isNull(4))
            assertEquals(true, it.isNull(5))
        }
        listOf("deck_cards", "matchups", "matchup_sideboard_changes", "combo_searches", "combo_matches")
            .forEach { table ->
                db.query("SELECT COUNT(*) FROM $table").use {
                    it.moveToFirst()
                    assertEquals(table, 1, it.getInt(0))
                }
            }
    }

    @Test
    fun migrate7To8_addsAiInfoThatLivesAndDiesWithItsMatchup() {
        helper.createDatabase(testDbName, 7).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, notes, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Elves', 'PAUPER', 'my notes', 1, 'TEXT', 10, 20)",
            )
            execSQL("INSERT INTO cards (id, name, colors, color_identity) VALUES (1, 'Llanowar Elves', '', 'G')")
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 1, 'MAIN', 4)")
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, format, notes, created_at, updated_at) " +
                    "VALUES (1, 1, 'Tron', 'PAUPER', 'advice', 5, 6)",
            )
            execSQL(
                "INSERT INTO matchup_sideboard_changes (id, matchup_id, card_id, action, quantity) " +
                    "VALUES (1, 1, 1, 'OUT', 2)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 8, true, *DatabaseMigrations.ALL)

        db.query("SELECT opponent_name, notes, updated_at FROM matchups").use {
            it.moveToFirst()
            assertEquals("Tron", it.getString(0))
            assertEquals("advice", it.getString(1))
            assertEquals(6L, it.getLong(2))
        }
        fun rows(table: String): Int = db.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }
        assertEquals(1, rows("decks"))
        assertEquals(1, rows("deck_cards"))
        assertEquals(1, rows("matchup_sideboard_changes"))
        assertEquals(0, rows("matchup_ai_info"))

        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL(
            "INSERT INTO matchup_ai_info (matchup_id, deck_fingerprint, generated_at, payload) " +
                "VALUES (1, 'f', 1, '{}')",
        )
        db.execSQL("DELETE FROM matchups WHERE id = 1")
        assertEquals(0, rows("matchup_ai_info"))
    }

    @Test
    fun migrate8To9_addsCardFiguresAndKeepsCards() {
        helper.createDatabase(testDbName, 8).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, notes, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Elves', 'PAUPER', 'my notes', 1, 'TEXT', 10, 20)",
            )
            execSQL("INSERT INTO cards (id, name, colors, color_identity) VALUES (1, 'Wellwisher', '', 'G')")
            execSQL(
                "INSERT INTO deck_cards (deck_id, card_id, board, quantity, set_code) " +
                    "VALUES (1, 1, 'MAIN', 4, 'ONS')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 9, true, *DatabaseMigrations.ALL)

        db.query(
            "SELECT c.name, c.power, c.toughness, dc.quantity, dc.set_code, dc.flavor_text " +
                "FROM deck_cards AS dc JOIN cards AS c ON c.id = dc.card_id",
        ).use {
            it.moveToFirst()
            assertEquals("Wellwisher", it.getString(0))
            assertEquals(true, it.isNull(1))
            assertEquals(true, it.isNull(2))
            assertEquals(4, it.getInt(3))
            assertEquals("ONS", it.getString(4))
            assertEquals(true, it.isNull(5))
        }
    }

    @Test
    fun migrate9To10_addsDeckAnalysesAndKeepsDecksWithTheirNotes() {
        helper.createDatabase(testDbName, 9).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, notes, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Elves', 'PAUPER', 'my notes', 1, 'TEXT', 10, 20)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 10, true, *DatabaseMigrations.ALL)

        db.query("SELECT notes FROM decks WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("my notes", it.getString(0))
        }
        db.execSQL(
            "INSERT INTO deck_coach_reports (deck_id, deck_fingerprint, created_at, payload) " +
                "VALUES (1, 'f', 30, '{}')",
        )
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("DELETE FROM decks WHERE id = 1")
        db.query("SELECT COUNT(*) FROM deck_coach_reports").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate10To11_givesTheExistingPlanAndAdviceToBothPlayOrders() {
        helper.createDatabase(testDbName, 10).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Burn', 'PAUPER', 0, 'TEXT', 10, 20)",
            )
            execSQL("INSERT INTO cards (id, name, colors, color_identity) VALUES (5, 'Pyroblast', 'R', 'R')")
            execSQL("INSERT INTO cards (id, name, colors, color_identity) VALUES (6, 'Lava Spike', 'R', 'R')")
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, format, notes, created_at, updated_at) " +
                    "VALUES (3, 1, 'Mono Blue', 'PAUPER', 'Be patient', 10, 20)",
            )
            execSQL("INSERT INTO matchup_sideboard_changes (matchup_id, card_id, action, quantity) VALUES (3, 5, 'IN', 2)")
            execSQL("INSERT INTO matchup_sideboard_changes (matchup_id, card_id, action, quantity) VALUES (3, 6, 'OUT', 2)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 11, true, *DatabaseMigrations.ALL)

        db.query("SELECT notes, notes_on_the_draw FROM matchups WHERE id = 3").use {
            it.moveToFirst()
            assertEquals("Be patient", it.getString(0))
            assertEquals("Be patient", it.getString(1))
        }
        db.query(
            "SELECT play_order, card_id, action, quantity FROM matchup_sideboard_changes " +
                "ORDER BY play_order DESC, action",
        ).use {
            val rows = buildList {
                while (it.moveToNext()) add("${it.getString(0)} ${it.getLong(1)} ${it.getString(2)} ${it.getInt(3)}")
            }
            assertEquals(
                listOf("ON_THE_PLAY 5 IN 2", "ON_THE_PLAY 6 OUT 2", "ON_THE_DRAW 5 IN 2", "ON_THE_DRAW 6 OUT 2"),
                rows,
            )
        }
    }

    @Test
    fun migrate11To12_addsMatchCommentsAndKeepsMatchups() {
        helper.createDatabase(testDbName, 11).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Burn', 'PAUPER', 0, 'TEXT', 10, 20)",
            )
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, format, notes, created_at, updated_at) " +
                    "VALUES (3, 1, 'Mono Blue', 'PAUPER', 'Be patient', 10, 20)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 12, true, *DatabaseMigrations.ALL)
        db.execSQL("PRAGMA foreign_keys = ON")

        db.query("SELECT notes FROM matchups WHERE id = 3").use {
            it.moveToFirst()
            assertEquals("Be patient", it.getString(0))
        }
        db.execSQL("INSERT INTO matchup_comments (matchup_id, text, created_at) VALUES (3, 'Close game', 30)")
        db.execSQL("DELETE FROM matchups WHERE id = 3")
        db.query("SELECT COUNT(*) FROM matchup_comments").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate12To13_addsMetagamesAndKeepsDecks() {
        helper.createDatabase(testDbName, 12).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Burn', 'PAUPER', 0, 'TEXT', 10, 20)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 13, true, *DatabaseMigrations.ALL)

        db.query("SELECT name FROM decks WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("Burn", it.getString(0))
        }
        db.execSQL("INSERT INTO format_metagames (format, text, updated_at) VALUES ('PAUPER', 'Many Elves', 30)")
        // A metagame belongs to the format, not to the decks of it.
        db.execSQL("DELETE FROM decks WHERE id = 1")
        db.query("SELECT text FROM format_metagames WHERE format = 'PAUPER'").use {
            it.moveToFirst()
            assertEquals("Many Elves", it.getString(0))
        }
    }

    @Test
    fun migrate13To14_dropsTheActiveFlagAndKeepsDecksWithEverythingOfTheirs() {
        helper.createDatabase(testDbName, 13).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, notes, is_active, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Elves', 'PAUPER', 'my notes', 1, 'TEXT', 10, 20)",
            )
            execSQL("INSERT INTO cards (id, name, colors, color_identity) VALUES (1, 'Llanowar Elves', '', 'G')")
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 1, 'MAIN', 4)")
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, format, notes, created_at, updated_at) " +
                    "VALUES (1, 1, 'Tron', 'PAUPER', 'advice', 5, 6)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 14, true, *DatabaseMigrations.ALL)

        db.query("SELECT * FROM decks").use {
            it.moveToFirst()
            assertEquals(-1, it.getColumnIndex("is_active"))
            assertEquals("Elves", it.getString(it.getColumnIndexOrThrow("name")))
            assertEquals("my notes", it.getString(it.getColumnIndexOrThrow("notes")))
            assertEquals(20L, it.getLong(it.getColumnIndexOrThrow("updated_at")))
        }
        fun rows(table: String): Int = db.query("SELECT COUNT(*) FROM $table").use {
            it.moveToFirst()
            it.getInt(0)
        }
        assertEquals(1, rows("deck_cards"))
        assertEquals(1, rows("matchups"))
        // The rebuilt table still owns its rows.
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("DELETE FROM decks WHERE id = 1")
        assertEquals(0, rows("deck_cards"))
        assertEquals(0, rows("matchups"))
    }

    @Test
    fun migrate14To15_deletesTheMaybeboardAndKeepsTheOtherCards() {
        helper.createDatabase(testDbName, 14).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Burn', 'PAUPER', 'TEXT', 10, 20)",
            )
            execSQL("INSERT INTO cards (id, name, color_identity) VALUES (1, 'Lightning Bolt', 'R')")
            execSQL("INSERT INTO cards (id, name, color_identity) VALUES (2, 'Fireblast', 'R')")
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 1, 'MAIN', 4)")
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 1, 'MAYBEBOARD', 1)")
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 2, 'MAYBEBOARD', 2)")
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 2, 'SIDEBOARD', 3)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 15, true, *DatabaseMigrations.ALL)

        db.query("SELECT card_id, board, quantity FROM deck_cards ORDER BY card_id").use {
            val rows = mutableListOf<Triple<Long, String, Int>>()
            while (it.moveToNext()) rows += Triple(it.getLong(0), it.getString(1), it.getInt(2))
            assertEquals(listOf(Triple(1L, "MAIN", 4), Triple(2L, "SIDEBOARD", 3)), rows)
        }
        db.query("SELECT updated_at FROM decks").use {
            it.moveToFirst()
            assertEquals(20L, it.getLong(0))
        }
    }

    @Test
    fun migrate15To16_addsLegalitiesAndRulingsAndKeepsCards() {
        helper.createDatabase(testDbName, 15).apply {
            execSQL(
                "INSERT INTO cards (id, name, color_identity, type_line) VALUES (1, 'Lightning Bolt', 'R', 'Instant')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 16, true, *DatabaseMigrations.ALL)

        db.query("SELECT type_line, legalities, scryfall_synced_at, rulings_synced_at FROM cards").use {
            it.moveToFirst()
            assertEquals("Instant", it.getString(0))
            assertTrue(it.isNull(1))
            assertTrue(it.isNull(2))
            assertTrue(it.isNull(3))
        }
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("INSERT INTO card_rulings (card_id, source, published_at, comment) VALUES (1, 'wotc', '2024-01-01', 'Text')")
        db.execSQL("DELETE FROM cards WHERE id = 1")
        db.query("SELECT COUNT(*) FROM card_rulings").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    @Test
    fun migrate16To17_addsTheWishListAndKeepsData() {
        helper.createDatabase(testDbName, 16).apply {
            execSQL(
                "INSERT INTO cards (id, name, color_identity, type_line) VALUES (1, 'Lightning Bolt', 'R', 'Instant')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 17, true, *DatabaseMigrations.ALL)

        db.query("SELECT name, color_identity FROM cards").use {
            it.moveToFirst()
            assertEquals("Lightning Bolt", it.getString(0))
            assertEquals("R", it.getString(1))
        }
        db.query("SELECT COUNT(*) FROM wishlist_items").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
        db.execSQL("INSERT INTO wishlist_items (card_name, quantity) VALUES ('Opt', 2)")
        db.query("SELECT quantity FROM wishlist_items WHERE card_name = 'Opt'").use {
            it.moveToFirst()
            assertEquals(2, it.getInt(0))
        }
    }

    @Test
    fun migrate17To18_addsThePriceCacheAndKeepsData() {
        helper.createDatabase(testDbName, 17).apply {
            execSQL("INSERT INTO wishlist_items (card_name, quantity) VALUES ('Opt', 2)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 18, true, *DatabaseMigrations.ALL)

        db.query("SELECT card_name, quantity FROM wishlist_items").use {
            it.moveToFirst()
            assertEquals("Opt", it.getString(0))
            assertEquals(2, it.getInt(1))
        }
        db.query("SELECT COUNT(*) FROM card_price_ranges").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
        db.execSQL(
            "INSERT INTO card_price_ranges (card_key, nonfoil_min, nonfoil_max, foil_min, foil_max) " +
                "VALUES ('opt', 100, 300, NULL, NULL)",
        )
        db.query("SELECT nonfoil_min, nonfoil_max, foil_min FROM card_price_ranges WHERE card_key = 'opt'").use {
            it.moveToFirst()
            assertEquals(100, it.getInt(0))
            assertEquals(300, it.getInt(1))
            assertTrue(it.isNull(2))
        }
    }

    @Test
    fun migrate18To19_addsThePrintingOfWishListCardsAndKeepsData() {
        helper.createDatabase(testDbName, 18).apply {
            execSQL("INSERT INTO wishlist_items (card_name, quantity) VALUES ('Opt', 2)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 19, true, *DatabaseMigrations.ALL)

        db.query("SELECT card_name, quantity, printing FROM wishlist_items").use {
            it.moveToFirst()
            assertEquals("Opt", it.getString(0))
            assertEquals(2, it.getInt(1))
            assertTrue(it.isNull(2))
        }
    }

    @Test
    fun migrate19To20_addsTheProtectionOfDeckCardsAndKeepsData() {
        helper.createDatabase(testDbName, 19).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Spy Walls', 'PAUPER', 'TEXT', 10, 20)",
            )
            execSQL("INSERT INTO cards (id, name, color_identity) VALUES (1, 'Land Grant', 'G')")
            execSQL("INSERT INTO deck_cards (deck_id, card_id, board, quantity) VALUES (1, 1, 'MAIN', 4)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 20, true, *DatabaseMigrations.ALL)

        db.query("SELECT quantity, is_protected FROM deck_cards").use {
            it.moveToFirst()
            assertEquals(4, it.getInt(0))
            assertEquals(0, it.getInt(1))
        }
        db.execSQL("UPDATE deck_cards SET is_protected = 1")
        db.query("SELECT is_protected FROM deck_cards").use {
            it.moveToFirst()
            assertEquals(1, it.getInt(0))
        }
    }

    @Test
    fun migrate20To21_addsTheWishlistSourceAndKeepsTheManualFlag() {
        helper.createDatabase(testDbName, 20).apply {
            execSQL("INSERT INTO wishlist_items (card_name, quantity) VALUES ('Opt', 2)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 21, true, *DatabaseMigrations.ALL)

        db.query("SELECT card_name, quantity, is_manual FROM wishlist_items").use {
            it.moveToFirst()
            assertEquals("Opt", it.getString(0))
            assertEquals(2, it.getInt(1))
            assertEquals(1, it.getInt(2))
        }
        db.query("SELECT COUNT(*) FROM wishlist_source").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
        db.execSQL(
            "INSERT INTO wishlist_source (id, public_id, url, last_synced_at) " +
                "VALUES (1, 'abc', 'https://moxfield.com/decks/abc', 10)",
        )
        db.query("SELECT public_id, url FROM wishlist_source").use {
            it.moveToFirst()
            assertEquals("abc", it.getString(0))
            assertEquals("https://moxfield.com/decks/abc", it.getString(1))
        }
    }

    @Test
    fun migrate21To22_addsTheAttemptTimeOfTheWishlistSource() {
        helper.createDatabase(testDbName, 21).apply {
            execSQL(
                "INSERT INTO wishlist_source (id, public_id, url, name, last_synced_at) " +
                    "VALUES (1, 'abc', 'https://moxfield.com/decks/abc', 'Wish list', 10)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 22, true, *DatabaseMigrations.ALL)

        db.query("SELECT public_id, last_synced_at, last_attempt_at FROM wishlist_source").use {
            it.moveToFirst()
            assertEquals("abc", it.getString(0))
            assertEquals(10L, it.getLong(1))
            assertTrue(it.isNull(2))
        }
    }

    @Test
    fun migrate23To24_addsTheWishlistSourceSnapshot() {
        helper.createDatabase(testDbName, 23).apply {
            execSQL(
                "INSERT INTO wishlist_source (id, public_id, url, name, last_synced_at) " +
                    "VALUES (1, 'abc', 'https://moxfield.com/decks/abc', 'Wish list', 10)",
            )
            execSQL("INSERT INTO wishlist_items (card_name, quantity, is_manual) VALUES ('Opt', 2, 0)")
            execSQL("INSERT INTO wishlist_items (card_name, quantity, is_manual) VALUES ('Sol Ring', 1, 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 24, true, *DatabaseMigrations.ALL)

        db.query("SELECT card_name, quantity FROM wishlist_source_items").use {
            it.moveToFirst()
            assertEquals("Opt", it.getString(0))
            assertEquals(2, it.getInt(1))
            assertTrue(!it.moveToNext())
        }
        db.execSQL("INSERT INTO wishlist_source_items (card_name, quantity) VALUES ('Shock', 1)")
        db.query("SELECT COUNT(*) FROM wishlist_source_items").use {
            it.moveToFirst()
            assertEquals(2, it.getInt(0))
        }
    }

    @Test
    fun migrate24To25_forcesTheNextReadOfTheWishlistSource() {
        helper.createDatabase(testDbName, 24).apply {
            execSQL(
                "INSERT INTO wishlist_source (id, public_id, url, name, last_synced_at, last_attempt_at) " +
                    "VALUES (1, 'abc', 'https://moxfield.com/decks/abc', 'Wish list', 10, 20)",
            )
            execSQL("INSERT INTO wishlist_source_items (card_name, quantity) VALUES ('Opt', 2)")
            execSQL("INSERT INTO wishlist_items (card_name, quantity, is_manual) VALUES ('Opt', 2, 0)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 25, true, *DatabaseMigrations.ALL)

        db.query("SELECT public_id, last_synced_at, last_attempt_at FROM wishlist_source").use {
            it.moveToFirst()
            assertEquals("abc", it.getString(0))
            assertEquals(10L, it.getLong(1))
            assertTrue(it.isNull(2))
        }
        db.query("SELECT COUNT(*) FROM wishlist_source_items").use {
            it.moveToFirst()
            assertEquals(1, it.getInt(0))
        }
        db.query("SELECT COUNT(*) FROM wishlist_items").use {
            it.moveToFirst()
            assertEquals(1, it.getInt(0))
        }
    }

    @Test
    fun migrate22To23_addsWhenAndWherePricesWereFetched() {
        helper.createDatabase(testDbName, 22).apply {
            execSQL(
                "INSERT INTO card_price_ranges (card_key, nonfoil_min, nonfoil_max, foil_min, foil_max) " +
                    "VALUES ('opt', 100, 200, NULL, NULL)",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 23, true, *DatabaseMigrations.ALL)

        db.query("SELECT card_key, nonfoil_min, nonfoil_max, fetched_at, source FROM card_price_ranges").use {
            it.moveToFirst()
            assertEquals("opt", it.getString(0))
            assertEquals(100, it.getInt(1))
            assertEquals(200, it.getInt(2))
            assertTrue(it.isNull(3))
            assertTrue(it.isNull(4))
        }
    }

    @Test
    fun migrate25To26_addsGameLogAndPriceHistoryTables() {
        helper.createDatabase(testDbName, 25).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Burn', 'MODERN', 'TEXT', 10, 20)",
            )
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, format, created_at, updated_at) " +
                    "VALUES (1, 1, 'Tron', 'MODERN', 10, 20)",
            )
            execSQL("INSERT INTO wishlist_items (card_name, quantity, is_manual) VALUES ('Opt', 2, 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 26, true, *DatabaseMigrations.ALL)

        db.query("SELECT name FROM decks WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("Burn", it.getString(0))
        }
        db.query("SELECT opponent_name FROM matchups WHERE id = 1").use {
            it.moveToFirst()
            assertEquals("Tron", it.getString(0))
        }
        db.execSQL(
            "INSERT INTO match_games (deck_id, matchup_id, game_number, result, play_order, seen_cards, played_at) " +
                "VALUES (1, 1, 2, 'WIN', 'ON_THE_DRAW', 'Relic of Progenitus\nBojuka Bog', 30)",
        )
        db.query("SELECT game_number, result, seen_cards FROM match_games").use {
            it.moveToFirst()
            assertEquals(2, it.getInt(0))
            assertEquals("WIN", it.getString(1))
            assertEquals("Relic of Progenitus\nBojuka Bog", it.getString(2))
        }
        db.execSQL(
            "INSERT INTO wishlist_price_history " +
                "(card_key, recorded_at, nonfoil_min, nonfoil_max, foil_min, foil_max, source) " +
                "VALUES ('opt', 30, 100, 200, NULL, NULL, 'TOPdeck')",
        )
        db.query("SELECT card_key, nonfoil_min, source FROM wishlist_price_history").use {
            it.moveToFirst()
            assertEquals("opt", it.getString(0))
            assertEquals(100, it.getInt(1))
            assertEquals("TOPdeck", it.getString(2))
        }
    }

    @Test
    fun migrate26To27_addsBestOfferAndSeenAuctions() {
        helper.createDatabase(testDbName, 26).apply {
            execSQL(
                "INSERT INTO wishlist_items (card_name, quantity, is_manual) VALUES ('Opt', 1, 1)",
            )
            execSQL(
                "INSERT INTO card_price_ranges (card_key, nonfoil_min, nonfoil_max, fetched_at, source) " +
                    "VALUES ('opt', 100, 200, 10, 'TOPdeck')",
            )
            execSQL(
                "INSERT INTO wishlist_price_history " +
                    "(card_key, recorded_at, nonfoil_min, nonfoil_max, source) " +
                    "VALUES ('opt', 10, 100, 200, 'TOPdeck')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 27, true, *DatabaseMigrations.ALL)

        db.query("SELECT card_key, nonfoil_min, best_price, best_seller, best_url FROM card_price_ranges").use {
            it.moveToFirst()
            assertEquals("opt", it.getString(0))
            assertEquals(100, it.getInt(1))
            assertTrue(it.isNull(2))
            assertTrue(it.isNull(3))
            assertTrue(it.isNull(4))
        }
        db.query("SELECT card_key, nonfoil_min, best_price FROM wishlist_price_history").use {
            it.moveToFirst()
            assertEquals("opt", it.getString(0))
            assertEquals(100, it.getInt(1))
            assertTrue(it.isNull(2))
        }
        db.execSQL(
            "UPDATE card_price_ranges SET best_price = 90, best_seller = 'Seller', best_url = 'https://topdeck.ru/x'",
        )
        db.execSQL(
            "INSERT INTO wishlist_seen_auctions (auction_id, card_key, seen_at) VALUES ('556066', 'opt', 30)",
        )
        db.query("SELECT auction_id, card_key, seen_at FROM wishlist_seen_auctions").use {
            it.moveToFirst()
            assertEquals("556066", it.getString(0))
            assertEquals("opt", it.getString(1))
            assertEquals(30L, it.getLong(2))
        }
    }

    @Test
    fun migrate27To28_turnsAiInfoIntoTiedGenerations() {
        helper.createDatabase(testDbName, 27).apply {
            execSQL(
                "INSERT INTO decks (id, name, format, source_type, created_at, updated_at) " +
                    "VALUES (1, 'Burn', 'MODERN', 'TEXT', 10, 20)",
            )
            execSQL(
                "INSERT INTO matchups (id, deck_id, opponent_name, format, created_at, updated_at) " +
                    "VALUES (1, 1, 'Tron', 'MODERN', 10, 20)",
            )
            execSQL(
                "INSERT INTO matchup_ai_info (matchup_id, deck_fingerprint, generated_at, payload) " +
                    "VALUES (1, 'f', 5, '{\"generation\":{}}')",
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(testDbName, 28, true, *DatabaseMigrations.ALL)

        db.query(
            "SELECT matchup_id, deck_fingerprint, generated_at, is_active, payload " +
                "FROM matchup_ai_generations",
        ).use {
            it.moveToFirst()
            assertEquals(1L, it.getLong(0))
            assertEquals("f", it.getString(1))
            assertEquals(5L, it.getLong(2))
            assertEquals(1, it.getInt(3))
            assertEquals("{\"generation\":{}}", it.getString(4))
        }
        db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'matchup_ai_info'").use {
            assertTrue(!it.moveToFirst())
        }
        // Generations live with their matchup and cannot be deleted apart from it.
        db.execSQL("PRAGMA foreign_keys = ON")
        db.execSQL("DELETE FROM matchups WHERE id = 1")
        db.query("SELECT COUNT(*) FROM matchup_ai_generations").use {
            it.moveToFirst()
            assertEquals(0, it.getInt(0))
        }
    }

    /** The latest exported schema must match the entities, otherwise Room fails on open. */
    @Test
    fun allMigrations_openWithCurrentEntities() {
        helper.createDatabase(testDbName, 1).close()

        Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            ComboBreakerDatabase::class.java,
            testDbName,
        ).addMigrations(*DatabaseMigrations.ALL)
            .build()
            .apply { openHelper.writableDatabase.close() }
            .close()
    }
}
