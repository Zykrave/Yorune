package com.zykrave.yorune

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.AnimatedVectorDrawable
import android.graphics.drawable.VectorDrawable
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SplashScreenTest {

    @Test
    fun splashTimingPolicy_waitsForBothMinimumDurationAndDataReadiness() {
        assertTrue(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 0L, isInitialDataReady = false))
        assertTrue(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 200L, isInitialDataReady = true))
        assertTrue(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 699L, isInitialDataReady = true))
        assertTrue(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 700L, isInitialDataReady = false))
        assertFalse(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 700L, isInitialDataReady = true))
        assertFalse(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 1_250L, isInitialDataReady = true))
    }

    @Test
    fun splashTimingPolicy_capsDurationAtTwoSecondsEvenWhenLoadingIsSlow() {
        assertTrue(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 1_999L, isInitialDataReady = false))
        assertFalse(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 2_000L, isInitialDataReady = false))
        assertFalse(SplashTimingPolicy.shouldKeepOnScreen(elapsedMs = 3_500L, isInitialDataReady = false))
    }

    @Test
    fun splashVectorAndAnimatedDrawables_inflateSuccessfully() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val staticLogo = ContextCompat.getDrawable(context, R.drawable.yorune_splash_logo)
        assertNotNull(staticLogo)
        assertTrue(staticLogo is VectorDrawable)
        assertEquals(288, staticLogo!!.intrinsicWidth)
        assertEquals(288, staticLogo.intrinsicHeight)

        val animatedLogo = ContextCompat.getDrawable(context, R.drawable.yorune_splash_animated)
        assertNotNull(animatedLogo)
        assertTrue(animatedLogo is AnimatedVectorDrawable)
    }

    @Test
    fun splashBackgroundColors_matchCreamLightAndCharcoalDark() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()

        val lightConfig = Configuration(baseContext.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_NO
        }
        val lightContext = baseContext.createConfigurationContext(lightConfig)
        assertEquals(
            Color.parseColor("#F2EBDD"),
            ContextCompat.getColor(lightContext, R.color.yorune_splash_bg)
        )

        val darkConfig = Configuration(baseContext.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val darkContext = baseContext.createConfigurationContext(darkConfig)
        assertEquals(
            Color.parseColor("#171512"),
            ContextCompat.getColor(darkContext, R.color.yorune_splash_bg)
        )
    }
}
