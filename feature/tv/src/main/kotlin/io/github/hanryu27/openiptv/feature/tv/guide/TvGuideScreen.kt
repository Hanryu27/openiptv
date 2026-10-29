package io.github.hanryu27.openiptv.feature.tv.guide

import androidx.compose.foundation.ScrollState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.domain.viewmodel.GuideScope
import io.github.hanryu27.openiptv.core.domain.viewmodel.GuideViewModel
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.EpgProgramme
import io.github.hanryu27.openiptv.core.model.canCatchUp
import io.github.hanryu27.openiptv.core.ui.components.ChannelLogo
import io.github.hanryu27.openiptv.core.ui.components.formatClock
import io.github.hanryu27.openiptv.core.ui.components.groupDisplayName
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.feature.tv.R
import java.util.concurrent.TimeUnit

private val DP_PER_MINUTE = 4.dp
private val CHANNEL_COLUMN = 200.dp
private val ROW_HEIGHT = 52.dp
private val RULER_HEIGHT = 32.dp
private val DETAIL_HEIGHT = 84.dp
private const val SLOT_MINUTES = 30L
private const val WINDOW_HOURS = 48L
private const val LEAD_MINUTES = 60L

/** Al abrir, la rejilla se desplaza para dejar la hora actual cerca del borde izquierdo. */
private const val SCROLL_BEFORE_NOW_MINUTES = 15L

/**
 * Rejilla de la guía con el mando (REQ-EPG-06, REQ-TV-02): canales en filas y tiempo en columnas. Izquierda y derecha
 * recorren los programas de un canal (la rejilla se desplaza sola), arriba y abajo cambian de canal, y OK reproduce.
 * Un panel inferior detalla el programa enfocado.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvGuideScreen(
    onOpenPlayer: () -> Unit,
    viewModel: GuideViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val version by viewModel.guideVersion.collectAsStateWithLifecycle()
    val nowMillis by rememberMinuteClock()
    var focused by remember { mutableStateOf<Pair<Channel, EpgProgramme?>?>(null) }
    val channels = state.channels
    val firstChip = remember { FocusRequester() }
    LaunchedEffect(state.scope != null) { if (state.scope != null) runCatching { firstChip.requestFocus() } }

    val windowStart = remember { floorToSlot(System.currentTimeMillis()) - TimeUnit.MINUTES.toMillis(LEAD_MINUTES) }
    val windowEnd = windowStart + TimeUnit.HOURS.toMillis(WINDOW_HOURS)
    val scroll = rememberScrollState()
    val density = LocalDensity.current
    LaunchedEffect(Unit) {
        val minutes = (LEAD_MINUTES - SCROLL_BEFORE_NOW_MINUTES).toInt()
        scroll.scrollTo(with(density) { (DP_PER_MINUTE * minutes).roundToPx() })
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.tv_guide_title), style = MaterialTheme.typography.headlineMedium)
        if (state.hasFavorites || !state.groups.isNullOrEmpty()) {
            ScopeChips(
                hasFavorites = state.hasFavorites,
                groups = state.groups.orEmpty().map { it.title },
                selected = state.scope,
                firstFocus = firstChip,
                onSelect = viewModel::select,
            )
        }
        when {
            channels == null -> Unit
            channels.isEmpty() ->
                Text(stringResource(R.string.tv_guide_empty), style = MaterialTheme.typography.bodyLarge)
            else -> {
                Box(Modifier.weight(1f)) {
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
                        // Terminado y con catch-up: desde el principio; si no, el canal.
                        onPlayProgramme = { index, programme ->
                            val channel = channels[index]
                            if (isCatchUp(channel, programme, nowMillis)) {
                                viewModel.playCatchup(channel, programme)
                            } else {
                                viewModel.play(channels, index)
                            }
                            onOpenPlayer()
                        },
                        onFocus = { channel, programme -> focused = channel to programme },
                    )
                }
                Detail(focused, nowMillis)
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ScopeChips(
    hasFavorites: Boolean,
    groups: List<String>,
    selected: GuideScope?,
    firstFocus: FocusRequester,
    onSelect: (GuideScope) -> Unit,
) {
    val scopes =
        remember(hasFavorites, groups) {
            (if (hasFavorites) listOf(GuideScope.Favorites) else emptyList()) +
                groups.map { GuideScope.Group(it) }
        }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        itemsIndexed(scopes) { index, scope ->
            FilterChip(
                selected = scope == selected,
                onClick = { onSelect(scope) },
                modifier = if (scope == selected) Modifier.focusRequester(firstFocus) else Modifier,
            ) {
                Text(
                    when (scope) {
                        GuideScope.Favorites -> stringResource(R.string.tv_guide_favorites)
                        is GuideScope.Group -> groupDisplayName(scope.title)
                    },
                )
            }
        }
    }
}

@Composable
private fun Grid(
    channels: List<Channel>,
    windowStart: Long,
    windowEnd: Long,
    nowMillis: Long,
    scroll: ScrollState,
    version: Long?,
    viewModel: GuideViewModel,
    onPlay: (Int) -> Unit,
    onPlayProgramme: (Int, EpgProgramme) -> Unit,
    onFocus: (Channel, EpgProgramme?) -> Unit,
) {
    val totalWidth = DP_PER_MINUTE * TimeUnit.MILLISECONDS.toMinutes(windowEnd - windowStart).toInt()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(RULER_HEIGHT)) {
            Box(Modifier.width(CHANNEL_COLUMN))
            Box(Modifier.weight(1f).horizontalScroll(scroll)) { Ruler(windowStart, windowEnd, totalWidth) }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                Row(Modifier.fillMaxWidth().height(ROW_HEIGHT)) {
                    ChannelCell(channel, onClick = { onPlay(index) }, onFocus = { onFocus(channel, null) })
                    Box(Modifier.weight(1f).fillMaxHeight().horizontalScroll(scroll)) {
                        ProgrammeRow(
                            channel = channel,
                            windowStart = windowStart,
                            windowEnd = windowEnd,
                            nowMillis = nowMillis,
                            totalWidth = totalWidth,
                            version = version,
                            viewModel = viewModel,
                            onPlay = { programme -> onPlayProgramme(index, programme) },
                            onFocus = { programme -> onFocus(channel, programme) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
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
                modifier = Modifier.width(DP_PER_MINUTE * SLOT_MINUTES.toInt()).padding(start = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ChannelCell(
    channel: Channel,
    onClick: () -> Unit,
    onFocus: () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier =
            Modifier
                .width(
                    CHANNEL_COLUMN,
                ).fillMaxHeight()
                .padding(1.dp)
                .onFocusChanged { if (it.isFocused) onFocus() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(4.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.primary,
                focusedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChannelLogo(channel.logoUrl, channel.name, size = 36.dp)
            Text(
                channel.name,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ProgrammeRow(
    channel: Channel,
    windowStart: Long,
    windowEnd: Long,
    nowMillis: Long,
    totalWidth: Dp,
    version: Long?,
    viewModel: GuideViewModel,
    onPlay: (EpgProgramme) -> Unit,
    onFocus: (EpgProgramme) -> Unit,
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
                    stringResource(R.string.tv_guide_no_programmes),
                    modifier = Modifier.padding(start = 12.dp).align(Alignment.CenterStart),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            return@Box
        }
        for (programme in list) {
            val start = maxOf(programme.startMillis, windowStart)
            val stop = minOf(programme.stopMillis, windowEnd)
            val onAir = programme.isOn(nowMillis)
            Surface(
                onClick = { onPlay(programme) },
                modifier =
                    Modifier
                        .offset(x = DP_PER_MINUTE * TimeUnit.MILLISECONDS.toMinutes(start - windowStart).toInt())
                        .width(DP_PER_MINUTE * TimeUnit.MILLISECONDS.toMinutes(stop - start).toInt())
                        .fillMaxHeight()
                        .padding(1.dp)
                        .onFocusChanged { if (it.isFocused) onFocus(programme) },
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(4.dp)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
                colors =
                    ClickableSurfaceDefaults.colors(
                        containerColor =
                            rowColor(
                                onAir,
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.surfaceVariant,
                            ),
                        contentColor =
                            rowColor(
                                onAir,
                                MaterialTheme.colorScheme.onPrimaryContainer,
                                MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        focusedContainerColor = MaterialTheme.colorScheme.primary,
                        focusedContentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
            ) {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text(
                        programme.title,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(formatClock(programme.startMillis), maxLines = 1, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Detalle del programa enfocado (o del canal, si el foco está en su nombre). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun Detail(
    focused: Pair<Channel, EpgProgramme?>?,
    nowMillis: Long,
) {
    Column(Modifier.fillMaxWidth().height(DETAIL_HEIGHT), verticalArrangement = Arrangement.Top) {
        val (channel, programme) = focused ?: return@Column
        if (programme == null) {
            Text(channel.name, style = MaterialTheme.typography.titleLarge)
            return@Column
        }
        Text(
            programme.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            listOfNotNull(
                channel.name,
                stringResource(
                    R.string.tv_guide_time_range,
                    formatClock(programme.startMillis),
                    formatClock(programme.stopMillis),
                ),
                programme.category,
            ).joinToString(" \u00b7 "),
            style = MaterialTheme.typography.bodyMedium,
        )
        programme.description?.let {
            Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        }
        if (isCatchUp(channel, programme, nowMillis)) {
            Text(
                stringResource(R.string.tv_guide_catchup_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** `true` si el programa ya terminó y el canal permite verlo desde el principio (REQ-PLAY-09). */
private fun isCatchUp(
    channel: Channel,
    programme: EpgProgramme,
    nowMillis: Long,
): Boolean = programme.stopMillis <= nowMillis && channel.canCatchUp(programme.startMillis, nowMillis)

private fun rowColor(
    onAir: Boolean,
    whenOnAir: Color,
    otherwise: Color,
): Color = if (onAir) whenOnAir else otherwise

private fun floorToSlot(millis: Long): Long {
    val slot = TimeUnit.MINUTES.toMillis(SLOT_MINUTES)
    return millis - millis % slot
}
