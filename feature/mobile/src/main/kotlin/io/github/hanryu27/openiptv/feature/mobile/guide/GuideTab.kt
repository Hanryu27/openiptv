package io.github.hanryu27.openiptv.feature.mobile.guide

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.domain.viewmodel.GuideScope
import io.github.hanryu27.openiptv.core.domain.viewmodel.GuideViewModel
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.EpgProgramme
import io.github.hanryu27.openiptv.core.model.canCatchUp
import io.github.hanryu27.openiptv.core.ui.components.ChannelLogo
import io.github.hanryu27.openiptv.core.ui.components.EmptyState
import io.github.hanryu27.openiptv.core.ui.components.formatClock
import io.github.hanryu27.openiptv.core.ui.components.groupDisplayName
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.feature.mobile.R
import java.util.concurrent.TimeUnit

private val DP_PER_MINUTE = 3.dp
private val CHANNEL_COLUMN = 104.dp
private val ROW_HEIGHT = 64.dp
private val RULER_HEIGHT = 28.dp
private const val SLOT_MINUTES = 30L
private const val WINDOW_HOURS = 48L
private const val LEAD_MINUTES = 60L

/** Al abrir, la rejilla se desplaza para dejar la hora actual cerca del borde izquierdo. */
private const val SCROLL_BEFORE_NOW_MINUTES = 15L

/** Rejilla de la guía (REQ-EPG-06): canales en filas, tiempo en columnas, con un desplazamiento horizontal común. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GuideTab(
    onOpenPlayer: () -> Unit,
    viewModel: GuideViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val version by viewModel.guideVersion.collectAsStateWithLifecycle()
    val nowMillis by rememberMinuteClock()
    var detail by remember { mutableStateOf<Pair<Int, EpgProgramme>?>(null) }
    val channels = state.channels

    // La ventana arranca una hora antes de la media hora en curso y no se mueve mientras la pantalla está abierta.
    val windowStart = remember { floorToSlot(System.currentTimeMillis()) - TimeUnit.MINUTES.toMillis(LEAD_MINUTES) }
    val windowEnd = windowStart + TimeUnit.HOURS.toMillis(WINDOW_HOURS)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        val minutes = (LEAD_MINUTES - SCROLL_BEFORE_NOW_MINUTES).toInt()
        scroll.scrollTo(with(density) { (DP_PER_MINUTE * minutes).roundToPx() })
    }

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.guide_title)) }) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.hasFavorites || !state.groups.isNullOrEmpty()) {
                ScopeChips(
                    hasFavorites = state.hasFavorites,
                    groups = state.groups.orEmpty().map { it.title },
                    selected = state.scope,
                    onSelect = viewModel::select,
                )
            }
            when {
                channels == null -> Unit
                channels.isEmpty() ->
                    EmptyState(
                        icon = Icons.Filled.CalendarMonth,
                        title = stringResource(R.string.guide_empty),
                        message = stringResource(R.string.guide_empty_message),
                    )
                else ->
                    Grid(
                        channels = channels,
                        windowStart = windowStart,
                        windowEnd = windowEnd,
                        nowMillis = nowMillis,
                        scroll = scroll,
                        version = version,
                        viewModel = viewModel,
                        onPlay = { index ->
                            viewModel.play(channels, index)
                            onOpenPlayer()
                        },
                        onDetail = { index, programme -> detail = index to programme },
                    )
            }
        }
    }

    detail?.let { (index, programme) ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(programme.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            R.string.guide_time_range,
                            formatClock(programme.startMillis),
                            formatClock(programme.stopMillis),
                        ),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    programme.category?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                    programme.description?.let { Text(it) }
                }
            },
            confirmButton = {
                val channel = channels?.getOrNull(index)
                Row {
                    // Un programa que ya empezó se puede ver desde el principio si el canal tiene catch-up.
                    if (channel != null && channel.canCatchUp(programme.startMillis, nowMillis)) {
                        TextButton(onClick = {
                            detail = null
                            viewModel.playCatchup(channel, programme)
                            onOpenPlayer()
                        }) { Text(stringResource(R.string.guide_catchup)) }
                    }
                    TextButton(onClick = {
                        detail = null
                        channels?.let {
                            viewModel.play(it, index)
                            onOpenPlayer()
                        }
                    }) { Text(stringResource(R.string.guide_watch)) }
                }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text(stringResource(R.string.guide_close)) } },
        )
    }
}

@Composable
private fun ScopeChips(
    hasFavorites: Boolean,
    groups: List<String>,
    selected: GuideScope?,
    onSelect: (GuideScope) -> Unit,
) {
    LazyRow(
        contentPadding =
            androidx.compose.foundation.layout
                .PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (hasFavorites) {
            item {
                FilterChip(
                    selected = selected == GuideScope.Favorites,
                    onClick = { onSelect(GuideScope.Favorites) },
                    label = { Text(stringResource(R.string.guide_favorites)) },
                    leadingIcon = { Icon(Icons.Filled.Star, contentDescription = null) },
                )
            }
        }
        items(groups.size) { index ->
            val title = groups[index]
            FilterChip(
                selected = selected == GuideScope.Group(title),
                onClick = { onSelect(GuideScope.Group(title)) },
                label = { Text(groupDisplayName(title)) },
            )
        }
    }
}

@Composable
private fun Grid(
    channels: List<Channel>,
    windowStart: Long,
    windowEnd: Long,
    nowMillis: Long,
    scroll: androidx.compose.foundation.ScrollState,
    version: Long?,
    viewModel: GuideViewModel,
    onPlay: (Int) -> Unit,
    onDetail: (Int, EpgProgramme) -> Unit,
) {
    val totalWidth = DP_PER_MINUTE * TimeUnit.MILLISECONDS.toMinutes(windowEnd - windowStart).toInt()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(RULER_HEIGHT)) {
            Box(Modifier.width(CHANNEL_COLUMN))
            Box(Modifier.weight(1f).horizontalScroll(scroll)) { Ruler(windowStart, windowEnd, totalWidth) }
        }
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                Row(Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
                    ChannelCell(channel, onClick = { onPlay(index) })
                    Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll)) {
                        ProgrammeRow(
                            channel = channel,
                            windowStart = windowStart,
                            windowEnd = windowEnd,
                            nowMillis = nowMillis,
                            totalWidth = totalWidth,
                            version = version,
                            viewModel = viewModel,
                            onDetail = { programme -> onDetail(index, programme) },
                        )
                    }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun Ruler(
    windowStart: Long,
    windowEnd: Long,
    totalWidth: Dp,
) {
    val slots = ((windowEnd - windowStart) / TimeUnit.MINUTES.toMillis(SLOT_MINUTES)).toInt()
    Row(Modifier.width(totalWidth).fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
        repeat(slots) { slot ->
            val start = windowStart + slot * TimeUnit.MINUTES.toMillis(SLOT_MINUTES)
            Text(
                formatClock(start),
                modifier = Modifier.width(DP_PER_MINUTE * SLOT_MINUTES.toInt()).padding(start = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun ChannelCell(
    channel: Channel,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .width(
                    CHANNEL_COLUMN,
                ).fillMaxHeight()
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ChannelLogo(channel.logoUrl, channel.name, size = 32.dp)
        Text(channel.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ProgrammeRow(
    channel: Channel,
    windowStart: Long,
    windowEnd: Long,
    nowMillis: Long,
    totalWidth: Dp,
    version: Long?,
    viewModel: GuideViewModel,
    onDetail: (EpgProgramme) -> Unit,
) {
    val programmes by produceState<List<EpgProgramme>?>(null, channel.id, channel.epgChannelId, version, windowStart) {
        value = viewModel.programmes(channel, windowStart, windowEnd)
    }
    val lineColor = MaterialTheme.colorScheme.primary
    val density = LocalDensity.current
    val nowX =
        with(density) { (DP_PER_MINUTE * TimeUnit.MILLISECONDS.toMinutes(nowMillis - windowStart).toInt()).toPx() }
    Box(
        Modifier
            .width(totalWidth)
            .fillMaxHeight()
            .drawBehind { drawLine(lineColor, Offset(nowX, 0f), Offset(nowX, size.height), strokeWidth = 2.dp.toPx()) },
    ) {
        val list = programmes
        if (list.isNullOrEmpty()) {
            if (list != null) {
                Text(
                    stringResource(R.string.guide_no_programmes),
                    modifier = Modifier.padding(start = 12.dp).align(Alignment.CenterStart),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            return@Box
        }
        for (programme in list) {
            val start = maxOf(programme.startMillis, windowStart)
            val stop = minOf(programme.stopMillis, windowEnd)
            val offset = DP_PER_MINUTE * TimeUnit.MILLISECONDS.toMinutes(start - windowStart).toInt()
            val width = DP_PER_MINUTE * TimeUnit.MILLISECONDS.toMinutes(stop - start).toInt()
            val onAir = programme.isOn(nowMillis)
            Box(
                Modifier
                    .offset(x = offset)
                    .width(width)
                    .fillMaxHeight()
                    .padding(1.dp)
                    .background(
                        if (onAir) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        RoundedCornerShape(4.dp),
                    ).clickable { onDetail(programme) }
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            ) {
                Column {
                    Text(
                        programme.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(formatClock(programme.startMillis), maxLines = 1, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

private fun floorToSlot(millis: Long): Long {
    val slot = TimeUnit.MINUTES.toMillis(SLOT_MINUTES)
    return millis - millis % slot
}
