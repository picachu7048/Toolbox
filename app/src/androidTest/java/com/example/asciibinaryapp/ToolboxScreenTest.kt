package com.example.asciibinaryapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class ToolboxScreenTest {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    @Before fun openConverter() {
        screen.onNodeWithText("Converter").performClick()
    }

    private fun tap(text: String) {
        screen.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun enter(text: String) {
        screen.onNodeWithTag("input").performScrollTo().performTextReplacement(text)
    }

    @Test fun roundTripsTextAndClearsHistoryWithoutStoringThePayload() {
        tap("Hex")
        enter("Test")
        tap("Convert")
        screen.onNodeWithTag("result").assertTextEquals("54 65 73 74")
        tap("Use as input")
        screen.onNodeWithTag("result").assertDoesNotExist()
        tap("Convert")
        screen.onNodeWithTag("result").assertTextEquals("Test")
        tap("Clear")
        screen.onNodeWithText("Test", substring = true, ignoreCase = false)
            .assertDoesNotExist()
        screen.onNodeWithText("Encode · Hex").assertExists()
        screen.onNodeWithText("Decode · Hex").assertExists()
        tap("Clear history")
        screen.onNodeWithText("Recent conversions").assertDoesNotExist()
        screen.onNodeWithText("Encode · Hex").assertDoesNotExist()
    }

    @Test fun invalidInputShowsAnErrorAndNeverCreatesAHistoryEntry() {
        tap("Binary")
        tap("Decode")
        enter("01000001 bad 01000010")
        tap("Convert")
        screen.onNodeWithText("position 2", substring = true, useUnmergedTree = true).assertExists()
        screen.onNodeWithTag("result").assertDoesNotExist()
        screen.onNodeWithText("Recent conversions").assertDoesNotExist()
        enter("01000001")
        tap("Convert")
        screen.onNodeWithTag("result").assertTextEquals("A")
        tap("Hex")
        screen.onNodeWithTag("result").assertDoesNotExist()
    }

    @Test fun sampleDecodesAndThemeSwitchPreservesResult() {
        tap("Base64")
        tap("Decode")
        tap("Try example")
        tap("Convert")
        screen.onNodeWithTag("result").assertTextEquals("SOC")
        screen.onNodeWithTag("theme").performScrollTo().performClick()
        screen.onNodeWithTag("result").assertTextEquals("SOC")
        tap("Encode")
        screen.onNodeWithTag("result").assertDoesNotExist()
    }

    @Test fun historyKeepsOnlyThreeSuccessfulEntries() {
        enter("A")
        tap("Convert")
        tap("Hex")
        repeat(3) { tap("Convert") }
        screen.onAllNodesWithText("Encode · Hex").assertCountEquals(3)
        screen.onNodeWithText("Encode · ASCII").assertDoesNotExist()
    }
}
