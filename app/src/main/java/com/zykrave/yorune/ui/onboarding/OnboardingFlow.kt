package com.zykrave.yorune.ui.onboarding

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.ui.theme.AccentPreset
import com.zykrave.yorune.ui.theme.CreamInkButtonLabel
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.ThemeMode
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.ui.theme.yoruneButtonColors
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonBorder
import com.zykrave.yorune.ui.theme.yoruneOutlinedButtonColors
import com.zykrave.yorune.viewmodel.YoruneViewModel

private const val STEP_WELCOME = 0
private const val STEP_PERMISSIONS = 1
private const val STEP_LOOK = 2

@Composable
fun OnboardingFlow(
    viewModel: YoruneViewModel,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    var currentStep by rememberSaveable { mutableIntStateOf(STEP_WELCOME) }
    var hasTriggeredMediaScan by rememberSaveable { mutableStateOf(false) }

    val triggerMediaScanOnce: () -> Unit = {
        if (!hasTriggeredMediaScan && !viewModel.scanStatus.value.isScanning) {
            hasTriggeredMediaScan = true
            viewModel.scanLibrary(showNotification = true)
        }
    }

    AnimatedContent(
        targetState = currentStep,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            if (extras.reducedMotion) {
                fadeIn(tween(150)) togetherWith fadeOut(tween(120))
            } else {
                val forward = targetState > initialState
                val enterOffset: (Int) -> Int = { fullWidth -> if (forward) fullWidth / 5 else -fullWidth / 5 }
                val exitOffset: (Int) -> Int = { fullWidth -> if (forward) -fullWidth / 6 else fullWidth / 6 }
                (slideInHorizontally(tween(240), initialOffsetX = enterOffset) + fadeIn(tween(220))) togetherWith
                    (slideOutHorizontally(tween(200), targetOffsetX = exitOffset) + fadeOut(tween(160)))
            }
        },
        label = "onboarding_step_transition"
    ) { step ->
        when (step) {
            STEP_WELCOME -> WelcomeScreen(
                onGetStarted = { currentStep = STEP_PERMISSIONS },
                onSkip = onFinish
            )
            STEP_PERMISSIONS -> PermissionsOnboardingScreen(
                onBack = { currentStep = STEP_WELCOME },
                onNext = { currentStep = STEP_LOOK },
                onSkip = onFinish,
                onMediaPermissionGranted = triggerMediaScanOnce
            )
            else -> LookOnboardingScreen(
                viewModel = viewModel,
                onBack = { currentStep = STEP_PERMISSIONS },
                onNext = onFinish,
                onSkip = onFinish
            )
        }
    }
}

@Composable
fun PermissionsOnboardingScreen(
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    onMediaPermissionGranted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val isApi33Plus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    BackHandler(onBack = onBack)

    // Current grant states
    var audioGranted by remember {
        mutableStateOf(
            if (isApi33Plus) isGranted(context, Manifest.permission.READ_MEDIA_AUDIO)
            else isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        )
    }
    var videoGranted by remember {
        mutableStateOf(
            if (isApi33Plus) isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
            else isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        )
    }
    var notificationsGranted by remember {
        mutableStateOf(
            !isApi33Plus || isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        )
    }

    // Track whether the user has tried requesting each permission in this flow
    var mediaRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var audioRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var videoRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var notifRequestedOnce by rememberSaveable { mutableStateOf(false) }

    val refreshPermissions: () -> Unit = {
        val hadMedia = audioGranted || videoGranted
        if (isApi33Plus) {
            audioGranted = isGranted(context, Manifest.permission.READ_MEDIA_AUDIO)
            videoGranted = isGranted(context, Manifest.permission.READ_MEDIA_VIDEO)
            notificationsGranted = isGranted(context, Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val storage = isGranted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
            audioGranted = storage
            videoGranted = storage
            notificationsGranted = true
        }
        val hasMediaNow = audioGranted || videoGranted
        if (!hadMedia && hasMediaNow) {
            onMediaPermissionGranted()
        }
    }

    // Refresh when returning from App Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaGroupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        mediaRequestedOnce = true
        if (isApi33Plus) {
            audioRequestedOnce = true
            videoRequestedOnce = true
        }
        refreshPermissions()
    }

    val audioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        audioRequestedOnce = true
        refreshPermissions()
    }

    val videoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        videoRequestedOnce = true
        refreshPermissions()
    }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        notifRequestedOnce = true
        refreshPermissions()
    }

    val openAppSettings: () -> Unit = {
        runCatching {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
            context.startActivity(intent)
        }
    }

    val audioPermanentlyDenied = isApi33Plus &&
        !audioGranted &&
        audioRequestedOnce &&
        activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_MEDIA_AUDIO)

    val videoPermanentlyDenied = isApi33Plus &&
        !videoGranted &&
        videoRequestedOnce &&
        activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_MEDIA_VIDEO)

    val legacyMediaPermanentlyDenied = !isApi33Plus &&
        !audioGranted &&
        mediaRequestedOnce &&
        activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.READ_EXTERNAL_STORAGE)

    val notifPermanentlyDenied = isApi33Plus &&
        !notificationsGranted &&
        notifRequestedOnce &&
        activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.POST_NOTIFICATIONS)

    val showSettingsButton = audioPermanentlyDenied ||
        videoPermanentlyDenied ||
        legacyMediaPermanentlyDenied ||
        notifPermanentlyDenied

    val cardShape = RoundedCornerShape(extras.cardRadius)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("onboarding_permissions_screen")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Permissions",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground
            )
            Text(
                text = "Yorune stays offline and only asks for what it needs to find and play your local files.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.mutedText
            )

            // Music and videos card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .creamInkCard(shape = cardShape)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = YoruneIcons.LibraryMusic,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = "Music and videos",
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Required",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(
                    text = "Needed to find and play audio and video files stored on your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.mutedText
                )

                if (isApi33Plus) {
                    // Audio row
                    PermissionStatusRow(
                        label = "Music (Audio)",
                        granted = audioGranted,
                        onAllow = {
                            if (!videoGranted && !mediaRequestedOnce) {
                                mediaGroupLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_MEDIA_AUDIO,
                                        Manifest.permission.READ_MEDIA_VIDEO
                                    )
                                )
                            } else {
                                audioLauncher.launch(Manifest.permission.READ_MEDIA_AUDIO)
                            }
                        },
                        permanentlyDenied = audioPermanentlyDenied,
                        testTag = "onboarding_allow_audio"
                    )
                    // Video row
                    PermissionStatusRow(
                        label = "Videos",
                        granted = videoGranted,
                        onAllow = {
                            if (!audioGranted && !mediaRequestedOnce) {
                                mediaGroupLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_MEDIA_AUDIO,
                                        Manifest.permission.READ_MEDIA_VIDEO
                                    )
                                )
                            } else {
                                videoLauncher.launch(Manifest.permission.READ_MEDIA_VIDEO)
                            }
                        },
                        permanentlyDenied = videoPermanentlyDenied,
                        testTag = "onboarding_allow_video"
                    )
                } else {
                    PermissionStatusRow(
                        label = "Storage access",
                        granted = audioGranted,
                        onAllow = {
                            mediaGroupLauncher.launch(
                                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                            )
                        },
                        permanentlyDenied = legacyMediaPermanentlyDenied,
                        testTag = "onboarding_allow_storage"
                    )
                }
            }

            // Notifications card (Android 13+ only)
            if (isApi33Plus) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .creamInkCard(shape = cardShape)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = YoruneIcons.Notifications,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Notifications",
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Optional",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.mutedText
                        )
                    }
                    Text(
                        text = "Shows the playback notification and lock-screen controls while music is playing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText
                    )
                    PermissionStatusRow(
                        label = "Playback notifications",
                        granted = notificationsGranted,
                        onAllow = { notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        permanentlyDenied = notifPermanentlyDenied,
                        testTag = "onboarding_allow_notifications"
                    )
                }
            }

            if (showSettingsButton) {
                OutlinedButton(
                    onClick = openAppSettings,
                    shape = RoundedCornerShape(999.dp),
                    colors = yoruneOutlinedButtonColors(),
                    border = yoruneOutlinedButtonBorder(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("onboarding_open_settings_button")
                ) {
                    Icon(
                        imageVector = YoruneIcons.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    CreamInkButtonLabel("Open app settings")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = onNext,
                shape = RoundedCornerShape(999.dp),
                colors = yoruneButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("onboarding_permissions_next_button")
            ) {
                CreamInkButtonLabel("Next")
            }
            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("onboarding_permissions_skip_button")
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.mutedText
                )
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    label: String,
    granted: Boolean,
    onAllow: () -> Unit,
    permanentlyDenied: Boolean,
    testTag: String
) {
    val colors = LocalYoruneColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        if (granted) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = YoruneIcons.CheckCircle,
                    contentDescription = "Allowed",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Allowed",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            OutlinedButton(
                onClick = onAllow,
                enabled = !permanentlyDenied,
                shape = RoundedCornerShape(999.dp),
                colors = yoruneOutlinedButtonColors(),
                border = yoruneOutlinedButtonBorder(),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .testTag(testTag)
            ) {
                CreamInkButtonLabel(if (permanentlyDenied) "Blocked" else "Allow")
            }
        }
    }
}

private fun isGranted(context: Context, permission: String): Boolean =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookOnboardingScreen(
    viewModel: YoruneViewModel,
    onBack: () -> Unit,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val cardShape = RoundedCornerShape(extras.cardRadius)
    val activeAccent = settings.activeAccentFor(extras.isDark)
    val activeCustomArgb = settings.activeCustomAccentFor(extras.isDark)

    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("onboarding_look_screen")
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Look",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground
            )
            Text(
                text = "Pick your theme and accent color. Changes apply right away and you can adjust them anytime in Settings.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.mutedText
            )

            // Theme Mode card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .creamInkCard(shape = cardShape)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeMode.entries.forEach { mode ->
                        val selected = settings.themeMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                            label = {
                                Text(
                                    text = mode.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("onboarding_theme_${mode.name.lowercase()}")
                        )
                    }
                }
            }

            // Accent Color card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .creamInkCard(shape = cardShape)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Accent Color · ${activeAccent.label}",
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface
                )
                Text(
                    text = "Default: Warm Ink Crimson",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.mutedText
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val selected = activeCustomArgb == null && activeAccent == preset
                        val swatchBg = if (extras.isDark) preset.darkColor else preset.lightColor
                        val checkTint = if (extras.isDark) preset.onDarkColor else preset.onLightColor
                        val swatchShape = RoundedCornerShape(extras.smallRadius)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(swatchShape)
                                .background(if (selected) colors.onSurface else colors.surface)
                                .border(
                                    width = 1.dp,
                                    color = if (selected) colors.onSurface else colors.outlineSubtle,
                                    shape = swatchShape
                                )
                                .clickable(role = Role.RadioButton) {
                                    viewModel.updateSettings { s ->
                                        s.copy(
                                            accentPreset = preset,
                                            lightAccentPreset = if (!s.usePerThemeAccent || !extras.isDark) preset else s.lightAccentPreset,
                                            darkAccentPreset = if (!s.usePerThemeAccent || extras.isDark) preset else s.darkAccentPreset,
                                            customAccentArgb = if (!s.usePerThemeAccent) null else s.customAccentArgb,
                                            lightCustomAccentArgb = if (!s.usePerThemeAccent || !extras.isDark) null else s.lightCustomAccentArgb,
                                            darkCustomAccentArgb = if (!s.usePerThemeAccent || extras.isDark) null else s.darkCustomAccentArgb
                                        )
                                    }
                                }
                                .testTag("onboarding_accent_${preset.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(if (selected) 40.dp else 44.dp)
                                    .clip(swatchShape)
                                    .background(swatchBg),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = YoruneIcons.Check,
                                        contentDescription = preset.label,
                                        tint = checkTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = onNext,
                shape = RoundedCornerShape(999.dp),
                colors = yoruneButtonColors(),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("onboarding_look_next_button")
            ) {
                CreamInkButtonLabel("Next")
            }
            TextButton(
                onClick = onSkip,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("onboarding_look_skip_button")
            ) {
                Text(
                    text = "Skip",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.mutedText
                )
            }
        }
    }
}
