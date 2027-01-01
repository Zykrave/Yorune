package com.zykrave.yorune

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.content.Intent
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.animation.PathInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.zykrave.yorune.data.local.OnboardingStore
import com.zykrave.yorune.data.local.PerformanceMode
import com.zykrave.yorune.data.local.SetupState
import com.zykrave.yorune.ui.navigation.YoruneShell
import com.zykrave.yorune.ui.onboarding.OnboardingFlow
import com.zykrave.yorune.ui.theme.ThemeMode
import com.zykrave.yorune.ui.theme.YoruneTheme
import com.zykrave.yorune.ui.theme.resolveCreamInkTheme
import com.zykrave.yorune.viewmodel.YoruneViewModel
import com.zykrave.yorune.widget.WidgetStateStore
import com.zykrave.yorune.widget.YoruneWidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal object SplashTimingPolicy {
    const val MIN_DURATION_MS: Long = 700L
    const val MAX_DURATION_MS: Long = 2_000L
    const val EXIT_FADE_DURATION_MS: Long = 200L
    const val EXIT_ICON_SCALE_TO: Float = 1.08f

    fun shouldKeepOnScreen(
        elapsedMs: Long,
        isInitialDataReady: Boolean,
        minDurationMs: Long = MIN_DURATION_MS,
        maxDurationMs: Long = MAX_DURATION_MS
    ): Boolean {
        if (elapsedMs >= maxDurationMs) return false
        return !isInitialDataReady || elapsedMs < minDurationMs
    }
}

class MainActivity : ComponentActivity() {

    private val viewModel: YoruneViewModel by viewModels()
    private val pendingResumeVideoUri = mutableStateOf<String?>(null)
    private val pendingResumeVideoPositionMs = mutableStateOf<Long?>(null)
    private val pendingOpenNowPlaying = mutableStateOf(false)
    private val pendingOpenTab = mutableStateOf<String?>(null)
    private val pendingExternalUri = mutableStateOf<Uri?>(null)
    private val pendingExternalMimeType = mutableStateOf<String?>(null)
    private val isInPipModeState = mutableStateOf(false)
    private val setupState = mutableStateOf(SetupState.LOADING)
    private val onboardingStore by lazy { OnboardingStore(applicationContext) }

    @Volatile
    private var isInitialDataReady: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val isColdStart = savedInstanceState == null
        val launchElapsedMs = SystemClock.elapsedRealtime()

        splashScreen.setKeepOnScreenCondition {
            if (!isColdStart) return@setKeepOnScreenCondition false
            val elapsedMs = SystemClock.elapsedRealtime() - launchElapsedMs
            SplashTimingPolicy.shouldKeepOnScreen(
                elapsedMs = elapsedMs,
                isInitialDataReady = isInitialDataReady,
                minDurationMs = COLD_START_MIN_SPLASH_MS,
                maxDurationMs = COLD_START_MAX_SPLASH_MS
            )
        }

        super.onCreate(savedInstanceState)

        isInitialDataReady = viewModel.isInitialStateReady.value
        applyThemeWindowBackground(viewModel.settings.value.themeMode)

        if (isColdStart) {
            scheduleSplashWakeups(launchElapsedMs)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                val iconView = runCatching { splashScreenView.iconView }.getOrNull()
                val animators = mutableListOf<Animator>(
                    ObjectAnimator.ofFloat(splashScreenView.view, View.ALPHA, 1f, 0f)
                )
                if (iconView != null) {
                    animators += ObjectAnimator.ofFloat(
                        iconView,
                        View.SCALE_X,
                        1f,
                        SplashTimingPolicy.EXIT_ICON_SCALE_TO
                    )
                    animators += ObjectAnimator.ofFloat(
                        iconView,
                        View.SCALE_Y,
                        1f,
                        SplashTimingPolicy.EXIT_ICON_SCALE_TO
                    )
                }
                var removed = false
                val safeRemove = {
                    if (!removed) {
                        removed = true
                        runCatching { splashScreenView.remove() }
                    }
                }
                AnimatorSet().apply {
                    playTogether(animators)
                    duration = SplashTimingPolicy.EXIT_FADE_DURATION_MS
                    interpolator = PathInterpolator(0.4f, 0f, 0.2f, 1f)
                    addListener(object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            safeRemove()
                        }

                        override fun onAnimationCancel(animation: Animator) {
                            safeRemove()
                        }
                    })
                    start()
                }
            }
        }
        isInPipModeState.value = isInPictureInPictureMode
        val transparentArgb = Color.Transparent.toArgb()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(transparentArgb, transparentArgb),
            navigationBarStyle = SystemBarStyle.auto(transparentArgb, transparentArgb)
        )
        if (savedInstanceState == null) {
            consumeIntent(intent)
        }
        lifecycleScope.launch {
            setupState.value = onboardingStore.loadAndPersistInitialState()
        }
        // Defer non-essential startup services (playback controller, stats, widget sync, update checks)
        // until after the first UI frame is scheduled on the compositor.
        window.decorView.post {
            viewModel.onFirstFrameRendered()
        }

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val perfTier by viewModel.performanceTier.collectAsStateWithLifecycle()
            val dynamicArtworkColor by viewModel.dynamicArtworkColor.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDark = when (settings.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.AMOLED -> true
                ThemeMode.SYSTEM -> systemDark
            }
            val isLowPerformance = perfTier.tier == PerformanceMode.LOW || settings.lowRamMode

            LaunchedEffect(isDark) {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(transparentArgb)
                } else {
                    SystemBarStyle.light(transparentArgb, transparentArgb)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
            }

            YoruneTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.activeAccentFor(isDark),
                fontChoice = settings.fontChoice,
                cornerScale = settings.cornerScale,
                animationSpeed = settings.animationSpeed,
                reducedMotion = settings.reducedMotion,
                hapticFeedback = settings.hapticFeedback,
                isLowPerformance = isLowPerformance,
                enableBlur = perfTier.enableBlur && !isLowPerformance,
                enableShadows = perfTier.enableShadows && !isLowPerformance,
                enableWaveEffects = perfTier.enableWaveEffects && !isLowPerformance,
                enableComplexAnimations = perfTier.enableComplexAnimations && !isLowPerformance,
                maxArtworkPx = perfTier.maxArtworkPx,
                thumbnailDecodeScale = perfTier.thumbnailDecodeScale,
                imageCrossfadeMs = perfTier.imageCrossfadeMs,
                motionMaster = settings.motionMaster,
                motionScreenTransitions = settings.motionScreenTransitions,
                motionPlayer = settings.motionPlayer,
                motionItemEntrance = settings.motionItemEntrance,
                motionItemEntranceOnScroll = settings.motionItemEntranceOnScroll,
                motionTopBar = settings.motionTopBar,
                motionArtScale = settings.motionArtScale,
                motionEdgeFade = settings.motionEdgeFade,
                motionEdgeFadeStrength = settings.motionEdgeFadeStrength,
                dynamicArtworkAccent = dynamicArtworkColor,
                customAccentColor = settings.activeCustomAccentFor(isDark)?.let { Color(it) }
            ) {
                val hasExternalOpen = pendingExternalUri.value != null
                when {
                    hasExternalOpen || setupState.value == SetupState.COMPLETED -> {
                        YoruneShell(
                            viewModel = viewModel,
                            pendingResumeVideoUri = pendingResumeVideoUri.value,
                            pendingResumeVideoPositionMs = pendingResumeVideoPositionMs.value,
                            onConsumePendingVideoUri = {
                                pendingResumeVideoUri.value = null
                                pendingResumeVideoPositionMs.value = null
                            },
                            pendingOpenNowPlaying = pendingOpenNowPlaying.value,
                            onConsumeOpenNowPlaying = { pendingOpenNowPlaying.value = false },
                            pendingOpenTab = pendingOpenTab.value,
                            onConsumeOpenTab = { pendingOpenTab.value = null },
                            pendingExternalUri = pendingExternalUri.value,
                            pendingExternalMimeType = pendingExternalMimeType.value,
                            onConsumeExternalUri = {
                                pendingExternalUri.value = null
                                pendingExternalMimeType.value = null
                            },
                            isInPipMode = isInPipModeState.value,
                            onExitApp = {
                                if (settings.stopPlaybackOnAppClose) {
                                    viewModel.playback.stopAndRelease()
                                }
                                finishAffinity()
                            }
                        )
                    }
                    setupState.value == SetupState.LOADING -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                        )
                    }
                    else -> {
                        val finishSetup: () -> Unit = {
                            setupState.value = SetupState.COMPLETED
                            lifecycleScope.launch {
                                onboardingStore.markSetupCompleted()
                            }
                        }
                        OnboardingFlow(
                            viewModel = viewModel,
                            onFinish = finishSetup
                        )
                    }
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState.value = isInPictureInPictureMode
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun applyThemeWindowBackground(themeMode: ThemeMode) {
        val systemDark = WidgetStateStore.isSystemDark(this)
        val isDark = when (themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK, ThemeMode.AMOLED -> true
            ThemeMode.SYSTEM -> systemDark
        }
        val resolved = resolveCreamInkTheme(
            mode = themeMode,
            systemDark = systemDark,
            accentPreset = viewModel.settings.value.activeAccentFor(isDark),
            dynamicArtworkAccent = null,
            customAccentColor = viewModel.settings.value.activeCustomAccentFor(isDark)?.let { Color(it) }
        )
        window.setBackgroundDrawable(ColorDrawable(resolved.colorScheme.background.toArgb()))
    }

    private fun scheduleSplashWakeups(launchElapsedMs: Long) {
        val requestPreDrawCheck = {
            window.decorView.postInvalidateOnAnimation()
        }
        lifecycleScope.launch {
            viewModel.isInitialStateReady.collect { ready ->
                isInitialDataReady = ready
                if (ready) {
                    requestPreDrawCheck()
                    runCatching { reportFullyDrawn() }
                }
            }
        }
        lifecycleScope.launch {
            val remainingMinMs = (COLD_START_MIN_SPLASH_MS - (SystemClock.elapsedRealtime() - launchElapsedMs))
                .coerceAtLeast(0L)
            if (remainingMinMs > 0L) {
                delay(remainingMinMs)
            }
            requestPreDrawCheck()

            val remainingMaxMs = (COLD_START_MAX_SPLASH_MS - (SystemClock.elapsedRealtime() - launchElapsedMs))
                .coerceAtLeast(0L)
            if (remainingMaxMs > 0L) {
                delay(remainingMaxMs)
            }
            requestPreDrawCheck()
        }
    }

    companion object {
        private const val COLD_START_MIN_SPLASH_MS = 300L
        private const val COLD_START_MAX_SPLASH_MS = 900L
    }

    private fun consumeIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data
            if (uri != null && (uri.scheme.equals("content", ignoreCase = true) || uri.scheme.equals("file", ignoreCase = true))) {
                // Keep URI read permission available for our process and MediaSessionService.
                if (uri.scheme.equals("content", ignoreCase = true)) {
                    runCatching {
                        val takeFlags = intent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                        if (takeFlags != 0) {
                            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                    }
                    runCatching {
                        grantUriPermission(packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                pendingExternalUri.value = uri
                pendingExternalMimeType.value = intent.type
                return
            }
        }
        val resumeUri = intent.getStringExtra(YoruneWidgetUpdater.EXTRA_RESUME_VIDEO_URI)
        if (!resumeUri.isNullOrBlank()) {
            val savedPos = intent.getLongExtra(YoruneWidgetUpdater.EXTRA_RESUME_VIDEO_POSITION_MS, -1L)
            pendingResumeVideoUri.value = resumeUri
            pendingResumeVideoPositionMs.value = savedPos.takeIf { it >= 0L }
            return
        }
        if (intent.getBooleanExtra(YoruneWidgetUpdater.EXTRA_OPEN_NOW_PLAYING, false)) {
            pendingOpenNowPlaying.value = true
            return
        }
        val targetTab = intent.getStringExtra(YoruneWidgetUpdater.EXTRA_OPEN_TAB)
        if (!targetTab.isNullOrBlank()) {
            pendingOpenTab.value = targetTab
        }
    }
}
