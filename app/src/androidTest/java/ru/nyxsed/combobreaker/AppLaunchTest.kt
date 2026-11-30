package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.feature.decks.library.DeckLibraryTestTags

/**
 * End-to-end smoke test of the app shell: Hilt graph, Room/DataStore wiring, navigation.
 * Runs against the real on-device database; the deck library is expected to be empty
 * because the app cannot create decks yet.
 */
@HiltAndroidTest
class AppLaunchTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    private fun string(@StringRes id: Int) = composeRule.activity.getString(id)

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun startsOnEmptyDeckLibrary() {
        composeRule.onNodeWithText(string(R.string.deck_library_title)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.deck_library_empty_title)).assertIsDisplayed()
    }

    @Test
    fun settingsAreOpenedFromTheTopBarAndShowStoredSettings() {
        composeRule.onNodeWithTag(DeckLibraryTestTags.SETTINGS).performClick()
        composeRule.onNodeWithText(string(R.string.settings_section_appearance)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.settings_theme_entry)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.settings_local_data)).assertIsDisplayed()

        composeRule.onNodeWithContentDescription(string(R.string.action_back)).performClick()
        composeRule.onNodeWithText(string(R.string.deck_library_empty_title)).assertIsDisplayed()
    }
}
