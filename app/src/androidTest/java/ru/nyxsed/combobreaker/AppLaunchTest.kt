package ru.nyxsed.combobreaker

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Smoke test: the app starts with the Hilt graph and opens the start destination. */
@HiltAndroidTest
class AppLaunchTest {

    @get:Rule(order = 0)
    val hiltRule = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun setUp() {
        hiltRule.inject()
    }

    @Test
    fun startDestinationIsDecks() {
        val title = composeRule.activity.getString(R.string.decks_title)
        composeRule.onNodeWithText(title).assertIsDisplayed()
    }
}
