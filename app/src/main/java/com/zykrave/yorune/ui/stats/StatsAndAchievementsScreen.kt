package com.zykrave.yorune.ui.stats

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zykrave.yorune.R
import com.zykrave.yorune.domain.AchievementEngine
import com.zykrave.yorune.ui.common.formatMinutesReadable
import com.zykrave.yorune.ui.theme.CreamInkBrushStroke
import com.zykrave.yorune.ui.theme.CreamInkHeroOverlayIconButton
import com.zykrave.yorune.ui.theme.CreamInkImmersiveHeroArtwork
import com.zykrave.yorune.ui.theme.CreamInkLargeNumeral
import com.zykrave.yorune.ui.theme.LocalYoruneColors
import com.zykrave.yorune.ui.theme.LocalYoruneExtras
import com.zykrave.yorune.ui.theme.YoruneIcons
import com.zykrave.yorune.ui.theme.creamInkCard
import com.zykrave.yorune.viewmodel.YoruneViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar

@Composable
fun StatsAndAchievementsScreen(
    viewModel: YoruneViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val totalAudioMs by viewModel.totalAudioMs.collectAsStateWithLifecycle()
    val totalVideoMs by viewModel.totalVideoMs.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayedTracks.collectAsStateWithLifecycle()
    val achievements by viewModel.achievements.collectAsStateWithLifecycle()
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    val accent = MaterialTheme.colorScheme.primary
    val listState = rememberLazyListState()

    val heroArtworkUri = remember(mostPlayed) {
        mostPlayed.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri
    }
    val unlockedCount = remember(achievements) { achievements.count { it.isUnlocked } }
    val streakDays by produceState(initialValue = 0L, key1 = history) {
        value = withContext(Dispatchers.Default) {
            AchievementEngine.computeActiveStreakDays(history)
        }
    }
    val monthlyBars by produceState(initialValue = listOf(0L, 0L, 0L, 0L, 0L, 0L), key1 = history) {
        value = withContext(Dispatchers.Default) {
            val buckets = LongArray(6)
            val nowCal = Calendar.getInstance()
            val curIdx = nowCal.get(Calendar.YEAR) * 12 + nowCal.get(Calendar.MONTH)
            history.forEach { entry ->
                val cal = Calendar.getInstance().apply { timeInMillis = entry.startedAt }
                val idx = cal.get(Calendar.YEAR) * 12 + cal.get(Calendar.MONTH)
                val diff = curIdx - idx
                if (diff in 0..5) buckets[5 - diff] += entry.durationListenedMs / 60_000L
            }
            buckets.toList()
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .navigationBarsPadding()
            .testTag("stats_screen"),
        contentPadding = PaddingValues(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "stats_hero_header", contentType = "stats_hero") {
            CreamInkImmersiveHeroArtwork(
                artworkUri = heroArtworkUri,
                contentDescription = "Listening statistics header artwork",
                heroHeight = 256.dp,
                scrollOffsetPx = {
                    if (listState.firstVisibleItemIndex == 0) {
                        listState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        600f
                    }
                },
                parallaxEnabled = settings.artworkParallax,
                showScreentone = true,
                statusBarActive = true
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .align(Alignment.TopCenter),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CreamInkHeroOverlayIconButton(
                        icon = YoruneIcons.ArrowBack,
                        contentDescription = stringResource(id = R.string.cd_back),
                        onClick = onBack,
                        modifier = Modifier.testTag("stats_back_button")
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 24.dp, vertical = 20.dp)
                ) {
                    Text(
                        text = "Listening Statistics",
                        style = MaterialTheme.typography.headlineLarge,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    CreamInkBrushStroke(width = 44.dp, height = 4.dp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "100% on-device activity · $unlockedCount/${achievements.size} milestones unlocked",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.84f)
                    )
                }
            }
        }

        item(key = "stats_kpi_primary", contentType = "stats_kpi") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatMetricCard(
                    label = "Music Time",
                    value = formatMinutesReadable(totalAudioMs),
                    accentValue = true,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    label = "Video Time",
                    value = formatMinutesReadable(totalVideoMs),
                    accentValue = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "stats_kpi_secondary", contentType = "stats_kpi") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                StatMetricCard(
                    label = "Active Streak",
                    value = "${streakDays}d",
                    accentValue = true,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    label = "Achievements",
                    value = "$unlockedCount/${achievements.size}",
                    accentValue = false,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "stats_activity_chart", contentType = "stats_chart") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .creamInkCard(RoundedCornerShape(extras.cardRadius))
                    .padding(16.dp)
            ) {
                Text(
                    "6-Month Offline Activity (minutes)",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(16.dp))
                val maxVal = (monthlyBars.maxOrNull() ?: 1L).coerceAtLeast(1L)
                Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                    val slot = size.width / monthlyBars.size
                    val barW = slot * 0.48f
                    monthlyBars.forEachIndexed { idx, mins ->
                        val frac = (mins.toFloat() / maxVal.toFloat()).coerceIn(0.06f, 1f)
                        val barH = size.height * frac
                        drawRoundRect(
                            color = if (mins > 0) accent else colors.outlineSubtle,
                            topLeft = Offset(idx * slot + (slot - barW) / 2f, size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(12f, 12f)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "100% on-device statistics. Included in Yorune backup & restore.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.mutedText
                )
            }
        }

        if (mostPlayed.isNotEmpty()) {
            item(key = "stats_most_played_header", contentType = "section_header") {
                Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                    Text(
                        "Most Played Tracks",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    CreamInkBrushStroke(width = 36.dp, height = 4.dp)
                }
            }
            items(mostPlayed.take(5), key = { it.uri }, contentType = { "top_track_row" }) { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .creamInkCard(RoundedCornerShape(extras.cardRadius))
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${track.playCount} plays", style = MaterialTheme.typography.labelLarge, color = accent, maxLines = 1, softWrap = false)
                }
            }
        }

        item(key = "stats_achievements_header", contentType = "section_header") {
            Column(modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
                Text(
                    "Achievements ($unlockedCount/${achievements.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                CreamInkBrushStroke(width = 36.dp, height = 4.dp)
            }
        }
        items(achievements, key = { it.code }, contentType = { "achievement_row" }) { badge ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .creamInkCard(RoundedCornerShape(extras.cardRadius))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(extras.smallRadius))
                        .background(if (badge.isUnlocked) MaterialTheme.colorScheme.primaryContainer else colors.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (badge.isUnlocked) YoruneIcons.EmojiEvents else YoruneIcons.Lock,
                        contentDescription = null,
                        tint = if (badge.isUnlocked) accent else colors.mutedText
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = badge.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Text(
                            text = "${badge.progress}/${badge.target}",
                            style = MaterialTheme.typography.labelMedium,
                            color = accent,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    Text(
                        text = badge.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.mutedText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { badge.progressFraction },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(extras.smallRadius)),
                        color = accent,
                        trackColor = colors.outlineSubtle
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    label: String,
    value: String,
    accentValue: Boolean,
    modifier: Modifier = Modifier
) {
    val extras = LocalYoruneExtras.current
    val colors = LocalYoruneColors.current
    Column(
        modifier = modifier
            .creamInkCard(RoundedCornerShape(extras.cardRadius))
            .padding(16.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.mutedText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(6.dp))
        CreamInkLargeNumeral(
            text = value,
            color = if (accentValue) MaterialTheme.colorScheme.primary else colors.onSurface
        )
    }
}
