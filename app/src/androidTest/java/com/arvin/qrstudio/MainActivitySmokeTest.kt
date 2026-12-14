package com.arvin.qrstudio

import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.test.ext.junit.runners.AndroidJUnit4

@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun homeOpensCreatorOnPhoneAndLargeScreens() {
        composeRule.onNodeWithText("QR Studio").assertExists()
        composeRule.onNodeWithText("Create a QR code").performClick()
        composeRule.onNodeWithText("QR content type").assertExists()
        composeRule.onNodeWithText("Export format & quality").assertExists()
    }

    @Test
    fun settingsScreenRemainsReachable() {
        composeRule.onNodeWithContentDescription("Open settings").performClick()
        composeRule.onNodeWithText("Appearance").assertExists()
        composeRule.onNodeWithText("QR Studio").assertExists()
    }
}
