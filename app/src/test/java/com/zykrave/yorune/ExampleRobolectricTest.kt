package com.zykrave.yorune

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Yorune", appName)
    }

    @Test
    fun `mainActivity launches and renders 4-tab bottom navigation and top-right settings`() {
        composeRule.mainClock.autoAdvance = false
        composeRule.mainClock.advanceTimeBy(2_500L)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("yorune_root_shell").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_music").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_videos").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_playlists").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_settings").assertDoesNotExist()
        composeRule.onNodeWithTag("home_customize_button").assertDoesNotExist()

        // Open Settings from Home top-right gear button and navigate back
        composeRule.onNodeWithTag("home_settings_button").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_back_button").assertIsDisplayed().performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()

        // Switch across Music, Videos, and Playlists tabs and verify top-right Settings button on each
        composeRule.onNodeWithTag("nav_tab_music").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("music_settings_button").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_videos").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("video_settings_button").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_tab_playlists").performClick()
        composeRule.mainClock.advanceTimeBy(400L)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("playlists_settings_button").assertIsDisplayed()
    }
}
