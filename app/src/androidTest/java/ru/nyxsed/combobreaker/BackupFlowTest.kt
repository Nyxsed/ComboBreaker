package ru.nyxsed.combobreaker

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.app.AppTestTags
import ru.nyxsed.combobreaker.app.navigation.TopLevelDestination
import ru.nyxsed.combobreaker.core.domain.error.AppResult
import ru.nyxsed.combobreaker.core.domain.integration.ImportedDeckCard
import ru.nyxsed.combobreaker.core.domain.repository.DeckContent
import ru.nyxsed.combobreaker.core.domain.repository.DeckRepository
import ru.nyxsed.combobreaker.core.model.DeckBoard
import ru.nyxsed.combobreaker.core.model.DeckFormat
import ru.nyxsed.combobreaker.core.model.DeckSource
import ru.nyxsed.combobreaker.core.model.DeckSourceType
import ru.nyxsed.combobreaker.feature.backup.domain.model.BackupResult
import ru.nyxsed.combobreaker.feature.backup.domain.model.DuplicateDecks
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupFiles
import ru.nyxsed.combobreaker.feature.backup.domain.repository.BackupRepository
import ru.nyxsed.combobreaker.feature.backup.presentation.BackupTestTags
import ru.nyxsed.combobreaker.feature.settings.SettingsTestTags
import java.io.File
import javax.inject.Inject

/**
 * Backups on a device: the screen is reached from the settings, and a backup goes through a
 * real file. The system's file picker is not driven here.
 */
@HiltAndroidTest
class BackupFlowTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Inject
    lateinit var decks: DeckRepository

    @Inject
    lateinit var backup: BackupRepository

    @Inject
    lateinit var files: BackupFiles

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    private fun waitForTag(tag: String) = composeRule.waitUntil(10_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun theScreenIsReachedFromTheSettings() {
        composeRule.onNodeWithTag(AppTestTags.tab(TopLevelDestination.SETTINGS)).performClick()
        waitForTag(SettingsTestTags.BACKUP)
        composeRule.onNodeWithTag(SettingsTestTags.BACKUP).performScrollTo().performClick()

        waitForTag(BackupTestTags.EXPORT)
        composeRule.onNodeWithTag(BackupTestTags.EXPORT).assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag(BackupTestTags.IMPORT).performScrollTo().assertIsEnabled()
    }

    @Test
    fun aBackupGoesThroughAFileAndOverwritesALongerOne() = runBlocking {
        decks.createDeck(
            DeckContent(
                "Burn", DeckFormat.PAUPER, null, DeckSource(DeckSourceType.TEXT),
                listOf(ImportedDeckCard("Lava Spike", 4, DeckBoard.MAIN)), DeckBoard.entries.toSet(),
            ),
        ) as AppResult.Success
        val file = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "backup-test.json")
        try {
            // An old, longer file: nothing of it may remain.
            file.writeText("x".repeat(100_000))
            val uri = Uri.fromFile(file).toString()
            val created = (backup.create() as BackupResult.Success).value

            files.write(uri, created.text) as BackupResult.Success
            val read = (files.read(uri) as BackupResult.Success).value

            assertEquals(created.text, read)
            val report = (backup.import(read, DuplicateDecks.ADD_COPY) as BackupResult.Success).value
            assertEquals(1, report.added.decks)
            assertEquals(2, decks.observeDeckSummaries().first().size)
        } finally {
            file.delete()
        }
    }
}
