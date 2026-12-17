package org.koitharu.kotatsu.stats.ui.compose

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.koitharu.kotatsu.BuildConfig
import org.koitharu.kotatsu.R
import org.koitharu.kotatsu.wrap.ui.common.WrapHue
import java.time.format.DateTimeFormatter

@Composable
internal fun AmethystStatsContent(
    state: StatsUiState,
    modifier: Modifier,
    onRangeSelect: (StatsRange) -> Unit,
    onAllCategoriesClick: () -> Unit,
    onCategoryToggle: (CategoryChip) -> Unit,
    onSeriesClick: (TopSeriesItem) -> Unit,
    onWrapClick: () -> Unit,
    onBackClick: (() -> Unit)?,
    onSeedDebugClick: (() -> Unit)?,
    onResetDebugClick: (() -> Unit)?,
    applyStatusBarsPadding: Boolean,
    extraBottomPadding: Dp,
    onRetry: () -> Unit,
) {
    val ink = colorResource(R.color.yomea_onSurface)
    val muted = colorResource(R.color.yomea_onSurfaceVariant)
    val accent = colorResource(R.color.yomea_primary)
    Column(
        modifier.fillMaxSize().background(colorResource(R.color.yomea_background))
            .nestedScroll(rememberNestedScrollInteropConnection())
            .then(if (applyStatusBarsPadding) Modifier.statusBarsPadding() else Modifier)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)
            .padding(top = 12.dp, bottom = 16.dp + extraBottomPadding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (onBackClick != null) {
            IconButton(onClick = onBackClick) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = ink)
            }
        }
        Text(stringResource(R.string.yomea_stats_eyebrow), color = accent, fontSize = 12.sp)
        Text(stringResource(R.string.yomea_stats_heading), color = ink, fontSize = 30.sp, fontFamily = FontFamily.Serif)
        Text(stringResource(R.string.yomea_stats_intro), color = muted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatsRange.entries.forEach { range ->
                AmethystStatsFilter(stringResource(range.titleResId), state.range == range) { onRangeSelect(range) }
            }
        }
        if (state.categories.isNotEmpty()) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AmethystStatsFilter(stringResource(R.string.collection_all), state.isUnfiltered, onAllCategoriesClick)
                state.categories.forEach { category ->
                    AmethystStatsFilter(category.title, category.isSelected) { onCategoryToggle(category) }
                }
            }
        }
        if (state.isLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = accent)
            Text(stringResource(R.string.loading_), color = muted)
        } else if (state.hasError) {
            AmethystStatsPanel {
                Text(stringResource(R.string.yomea_stats_error), color = ink)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.yomea_stats_retry), color = accent) }
            }
        } else {
            val metrics = listOf(
                stringResource(R.string.yomea_stats_time) to formatDuration(state.totalMinutes),
                stringResource(R.string.yomea_stats_chapters_est) to formatCount(state.chaptersRead),
                stringResource(R.string.yomea_stats_pages) to formatCount(state.pagesRead),
                stringResource(R.string.yomea_stats_series) to formatCount(state.seriesCount),
                stringResource(R.string.yomea_stats_streak) to formatCount(state.currentStreak),
                stringResource(R.string.yomea_stats_sessions) to formatCount(state.sessions),
            )
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val scale = LocalDensity.current.fontScale
                val columns = if (maxWidth >= 600.dp && scale <= 1.3f) 3 else if (maxWidth >= 260.dp && scale <= 1.15f) 2 else 1
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    metrics.chunked(columns).forEach { group ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            group.forEach { (label, value) ->
                                AmethystStatsPanel(Modifier.weight(1f)) {
                                    Text(label, color = muted, fontSize = 13.sp)
                                    Text(value, color = accent, fontSize = 25.sp, fontFamily = FontFamily.Serif)
                                }
                            }
                            repeat(columns - group.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Text(stringResource(R.string.yomea_stats_estimate_note), color = muted, fontSize = 12.sp)
            if (state.sessions == 0) Text(stringResource(R.string.yomea_stats_empty), color = muted)
            AmethystStatsPanel {
                Text(stringResource(R.string.yomea_stats_week), fontFamily = FontFamily.Serif, fontSize = 22.sp, color = ink)
                Text(stringResource(R.string.yomea_stats_week_note), color = muted, fontSize = 12.sp)
                val week = state.lastSevenDays
                val max = week.maxOfOrNull { it.minutes }?.coerceAtLeast(1) ?: 1
                // Each day is also provided as text, so a chart is not the only way to read the data.
                week.forEach { day ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(day.date.format(DateTimeFormatter.ofPattern("dd/MM")), color = muted, fontSize = 13.sp)
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f).height(12.dp).background(colorResource(R.color.yomea_chip), RoundedCornerShape(6.dp))) {
                            if (day.minutes > 0) Box(Modifier.fillMaxWidth((day.minutes.toFloat()/max).coerceIn(0f,1f)).fillMaxHeight().background(accent, RoundedCornerShape(6.dp)))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(formatDuration(day.minutes), color = ink, fontSize = 13.sp)
                    }
                }
            }
            if (state.showWrapBanner) {
                AmethystStatsPanel {
                    Text(stringResource(R.string.wrap_banner_title, state.wrapYear), color = ink, fontFamily = FontFamily.Serif, fontSize = 21.sp)
                    TextButton(onClick = onWrapClick) { Text(stringResource(R.string.wrap_banner_text), color = accent) }
                }
            }
            if (state.topSeries.isNotEmpty()) {
                Text(stringResource(R.string.yomea_stats_top), fontFamily = FontFamily.Serif, fontSize = 22.sp, color = ink)
                state.topSeries.forEach { item ->
                    Surface(onClick = { onSeriesClick(item) }, modifier = Modifier.fillMaxWidth(), color = colorResource(R.color.yomea_surfaceContainer), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp,colorResource(R.color.yomea_rim))) {
                        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StatsCover(title = item.title, coverUrl = item.coverUrl, hue = WrapHue.VIOLET, caption = item.source, source = item.mangaSource, shape = RoundedCornerShape(10.dp), modifier = Modifier.width(48.dp).height(72.dp))
                            Column(Modifier.weight(1f)) {
                                Text(item.title, color = ink, fontFamily = FontFamily.Serif, fontSize = 17.sp)
                                Text(item.source, color = muted, fontSize = 12.sp)
                                Text(formatDuration(item.minutes), color = accent)
                                Text(stringResource(R.string.yomea_stats_progress, formatPercent(item.progress)), color = muted, fontSize = 12.sp)
                            }
                        }
                    }
                }
                if (state.otherMinutes > 0) Text(stringResource(R.string.yomea_stats_other, formatDuration(state.otherMinutes)), color = muted)
            }
        }
        if (BuildConfig.DEBUG && onSeedDebugClick != null) {
            TextButton(onClick = onSeedDebugClick) { Text("Seed (debug)") }
            if (onResetDebugClick != null) TextButton(onClick = onResetDebugClick) { Text("Reset (debug)") }
        }
    }
}

@Composable
private fun AmethystStatsPanel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier = modifier.fillMaxWidth(), color = colorResource(R.color.yomea_surfaceContainer),
        shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp,colorResource(R.color.yomea_rim))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content)
    }
}

@Composable
private fun AmethystStatsFilter(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Surface(shape = shape, color = colorResource(if (selected) R.color.yomea_primaryContainer else R.color.yomea_surfaceContainer),
        border = BorderStroke(1.dp, colorResource(if (selected) R.color.yomea_primary else R.color.yomea_rim))) {
        Box(Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center) {
            Text(label, color = colorResource(if (selected) R.color.yomea_onPrimaryContainer else R.color.yomea_onSurface), fontSize = 14.sp)
        }
    }
}
