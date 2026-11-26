package ru.nyxsed.combobreaker

import androidx.annotation.StringRes
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import ru.nyxsed.combobreaker.core.designsystem.component.FEATURE_STUB_TEST_TAG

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

    /** Bottom navigation item (tab labels may coincide with screen titles). */
    private fun tab(@StringRes label: Int): SemanticsNodeInteraction =
        composeRule.onNode(hasText(string(label)) and isSelectable())

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun startsOnEmptyDeckLibrary() {
        tab(R.string.nav_decks).assertIsSelected()
        composeRule.onNodeWithText(string(R.string.deck_library_empty_title)).assertIsDisplayed()
    }

    @Test
    fun stubSectionsAreClearlyMarked() {
        listOf(R.string.nav_play_mode, R.string.nav_card_pool, R.string.nav_combos).forEach { label ->
            tab(label).performClick()
            tab(label).assertIsSelected()
            composeRule.onNodeWithTag(FEATURE_STUB_TEST_TAG).assertIsDisplayed()
            composeRule.onNodeWithText(string(R.string.status_in_development)).assertIsDisplayed()
        }
    }

    @Test
    fun settingsScreenShowsStoredSettings() {
        tab(R.string.nav_settings).performClick()
        composeRule.onNodeWithText(string(R.string.settings_section_appearance)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.theme_system)).assertIsDisplayed()
        composeRule.onNodeWithText(string(R.string.settings_local_data)).assertIsDisplayed()
    }
}
