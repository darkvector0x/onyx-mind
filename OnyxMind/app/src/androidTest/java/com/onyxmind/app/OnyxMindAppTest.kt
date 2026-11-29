package com.onyxmind.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.onyxmind.app.ui.navigation.OnyxMindApp
import org.junit.Rule
import org.junit.Test

class OnyxMindAppTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun modelSelectionAndDownloadedEmptyStateAreReachable() {
        composeRule.setContent { OnyxMindApp() }

        composeRule.onNodeWithText("Modell auswählen").performClick()
        composeRule.onNodeWithText("Dein KI-Modell").assertIsDisplayed()
        composeRule.onNodeWithText("Heruntergeladen").performClick()
        composeRule.onNodeWithText("Keine Modelle gefunden").assertIsDisplayed()
    }

    @Test
    fun settingsAreReachableThroughMainNavigation() {
        composeRule.setContent { OnyxMindApp() }

        composeRule.onNodeWithText("Optionen").performClick()
        composeRule.onNodeWithText("Einstellungen").assertIsDisplayed()
        composeRule.onNodeWithText("Antwortverhalten").assertIsDisplayed()
    }
}
