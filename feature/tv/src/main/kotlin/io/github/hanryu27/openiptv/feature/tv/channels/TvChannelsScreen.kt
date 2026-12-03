package io.github.hanryu27.openiptv.feature.tv.channels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.model.ref
import io.github.hanryu27.openiptv.core.presentation.BrowseUiState
import io.github.hanryu27.openiptv.core.presentation.BrowseViewModel
import io.github.hanryu27.openiptv.core.ui.components.groupDisplayName
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.components.TvChannelRow
import io.github.hanryu27.openiptv.feature.tv.components.TvTextInputDialog
import kotlinx.coroutines.delay

/**
 * Canales en TV (REQ-TV-02 y 06): grupos a la izquierda y los canales del grupo enfocado a la derecha, con búsqueda
 * y filtro por fuente. Las listas son perezosas, así que listas de miles de canales no cuestan más al dibujar.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvChannelsScreen(
    onOpenPlayer: () -> Unit,
    viewModel: BrowseViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nowNext by viewModel.nowNext.collectAsStateWithLifecycle()
    val nowMillis by rememberMinuteClock()
    var searching by remember { mutableStateOf(false) }
    // Grupo con el foco. Se resalta al momento, pero sus canales solo se cargan si el foco se queda en él un poco: al
    // recorrer la lista rápido no se carga y dibuja la lista de cada grupo por el que se pasa.
    var focusedGroup by remember { mutableStateOf<String?>(null) }

    fun open(group: String) {
        if (group == BrowseUiState.ALL_CHANNELS) viewModel.openAllChannels() else viewModel.openGroup(group)
    }
    LaunchedEffect(focusedGroup) {
        val group = focusedGroup ?: return@LaunchedEffect
        delay(GROUP_OPEN_DELAY_MS)
        open(group)
    }
    val groups = remember(state.groups) { state.groups.orEmpty().filterNot { it.hidden } }

    // Siempre hay un grupo abierto: así el panel de canales nunca está vacío por no haber elegido uno.
    // Si se ofrece «Todos los canales», es lo primero de la lista y lo que se abre.
    LaunchedEffect(groups, state.openGroup, state.allChannelsCount) {
        val stillThere =
            if (state.showingAllChannels) {
                state.allChannelsCount != null
            } else {
                groups.any { it.title == state.openGroup }
            }
        if (!stillThere) {
            when {
                state.allChannelsCount != null -> viewModel.openAllChannels()
                else -> groups.firstOrNull()?.let { viewModel.openGroup(it.title) }
            }
        }
    }

    fun play(
        channels: List<Channel>,
        index: Int,
    ) {
        viewModel.play(channels, index)
        onOpenPlayer()
    }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TopBar(state, onSearch = {
            searching = true
        }, onClearSearch = { viewModel.onQuery("") }, onSelectSource = viewModel::selectSource)
        when {
            state.sources.isEmpty() && state.groups != null ->
                Text(
                    stringResource(R.string.tv_channels_no_sources),
                    style = MaterialTheme.typography.bodyLarge,
                )
            // Hay fuentes pero ningún canal: la importación falló o falta la contraseña de una cuenta.
            !state.hasChannels && state.groups != null && state.results == null ->
                Text(
                    stringResource(R.string.tv_channels_no_channels),
                    style = MaterialTheme.typography.bodyLarge,
                )
            state.results != null -> {
                val results = state.results.orEmpty()
                if (results.isEmpty()) {
                    Text(
                        stringResource(R.string.tv_channels_no_results, state.query.trim()),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                } else {
                    ChannelList(
                        results,
                        state,
                        showGroup = true,
                        nowNext = nowNext,
                        nowMillis = nowMillis,
                        onPlay = ::play,
                        onToggleFavorite = viewModel::toggleFavorite,
                    )
                }
            }
            else ->
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    GroupList(
                        groups,
                        highlighted = focusedGroup ?: state.openGroup,
                        state.allChannelsCount,
                        state.cinemaTitles,
                        onFocus = { focusedGroup = it },
                        // OK abre el grupo sin esperar, antes de pasar el foco a sus canales.
                        onOpenNow = ::open,
                        modifier = Modifier.width(360.dp),
                    )
                    if (state.groupChannels.isEmpty()) {
                        Text(stringResource(R.string.tv_channels_empty), style = MaterialTheme.typography.bodyLarge)
                    } else {
                        ChannelList(
                            state.groupChannels,
                            state,
                            nowNext = nowNext,
                            nowMillis = nowMillis,
                            onPlay = ::play,
                            onToggleFavorite = viewModel::toggleFavorite,
                        )
                    }
                }
        }
    }

    if (searching) {
        TvTextInputDialog(
            title = stringResource(R.string.tv_channels_search_hint),
            initial = state.query,
            keyboardType = KeyboardType.Text,
            onConfirm = {
                viewModel.onQuery(it)
                searching = false
            },
            onDismiss = { searching = false },
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun TopBar(
    state: BrowseUiState,
    onSearch: () -> Unit,
    onClearSearch: () -> Unit,
    onSelectSource: (Long?) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.tv_channels_title), style = MaterialTheme.typography.headlineMedium)
        if (state.hasChannels) {
            Button(onClick = onSearch) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Text(stringResource(R.string.tv_channels_search), modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (state.query.isNotBlank()) {
            Button(
                onClick = onClearSearch,
            ) { Text(stringResource(R.string.tv_channels_search_clear, state.query.trim())) }
        }
        if (state.sources.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(start = 12.dp)) {
                item {
                    FilterChip(selected = state.selectedSourceId == null, onClick = { onSelectSource(null) }) {
                        Text(stringResource(R.string.tv_channels_all_sources))
                    }
                }
                items(state.sources.size) { index ->
                    val source = state.sources[index]
                    FilterChip(
                        selected = state.selectedSourceId == source.id,
                        onClick = { onSelectSource(source.id) },
                    ) {
                        Text(source.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun GroupList(
    groups: List<io.github.hanryu27.openiptv.core.model.ChannelGroup>,
    highlighted: String?,
    allChannelsCount: Int?,
    cinemaTitles: Set<String>,
    onFocus: (String) -> Unit,
    onOpenNow: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(groups.isEmpty()) { if (groups.isNotEmpty()) runCatching { firstFocus.requestFocus() } }
    // Los grupos de vídeo a la carta van al final, plegados bajo «Canales VOD» (D40).
    val (vod, live) = groups.partition { it.isVod(cinemaTitles) }
    // Si el grupo abierto es de VOD la sección ya está desplegada.
    var vodOpen by remember { mutableStateOf(false) }
    val showVod = vodOpen || vod.any { it.title == highlighted }
    LazyColumn(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // «Todos los canales» va primero y se abre al enfocarlo, como los grupos.
        if (allChannelsCount != null) {
            item(key = "all-channels") {
                ListItem(
                    selected = highlighted == BrowseUiState.ALL_CHANNELS,
                    onClick = {
                        onOpenNow(BrowseUiState.ALL_CHANNELS)
                        focusManager.moveFocus(FocusDirection.Right)
                    },
                    modifier =
                        Modifier
                            .focusRequester(firstFocus)
                            .onFocusChanged { if (it.isFocused) onFocus(BrowseUiState.ALL_CHANNELS) },
                    headlineContent = { Text(stringResource(R.string.tv_channels_all)) },
                    supportingContent = {
                        Text(
                            pluralStringResource(R.plurals.tv_channels_group_count, allChannelsCount, allChannelsCount),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                )
            }
        }
        itemsIndexed(live, key = { _, group -> "${group.sourceId}/${group.title}" }) { index, group ->
            val focus = if (index == 0 && allChannelsCount == null) firstFocus else null
            GroupItem(group, group.title == highlighted, onFocus, onOpenNow, focusManager, focus)
        }
        if (vod.isNotEmpty()) {
            item(key = "vod-header") {
                ListItem(
                    selected = false,
                    onClick = { vodOpen = !vodOpen },
                    modifier = if (live.isEmpty()) Modifier.focusRequester(firstFocus) else Modifier,
                    headlineContent = { Text(stringResource(R.string.tv_channels_vod_section)) },
                    supportingContent = {
                        Text(
                            pluralStringResource(R.plurals.tv_channels_vod_group_count, vod.size, vod.size),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    },
                    trailingContent = {
                        Icon(
                            if (showVod) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                        )
                    },
                )
            }
            if (showVod) {
                itemsIndexed(vod, key = { _, group -> "${group.sourceId}/${group.title}" }) { _, group ->
                    GroupItem(group, group.title == highlighted, onFocus, onOpenNow, focusManager, null)
                }
            }
        }
    }
}

@Composable
private fun GroupItem(
    group: io.github.hanryu27.openiptv.core.model.ChannelGroup,
    selected: Boolean,
    onFocus: (String) -> Unit,
    onOpenNow: (String) -> Unit,
    focusManager: FocusManager,
    firstFocus: FocusRequester?,
) {
    ListItem(
        selected = selected,
        onClick = {
            onOpenNow(group.title)
            focusManager.moveFocus(FocusDirection.Right)
        },
        modifier =
            Modifier
                .let { if (firstFocus != null) it.focusRequester(firstFocus) else it }
                // El grupo enfocado se abre solo, sin pulsar OK, cuando el foco se detiene en él.
                .onFocusChanged { if (it.isFocused) onFocus(group.title) },
        headlineContent = {
            Text(
                groupDisplayName(group.title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(
                pluralStringResource(R.plurals.tv_channels_group_count, group.channelCount, group.channelCount),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
    )
}

@Composable
private fun ChannelList(
    channels: List<Channel>,
    state: BrowseUiState,
    nowNext: Map<Long, NowNext>,
    nowMillis: Long,
    onPlay: (List<Channel>, Int) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    showGroup: Boolean = false,
) {
    Box(modifier.fillMaxWidth()) {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                TvChannelRow(
                    channel = channel,
                    isFavorite = channel.ref in state.favorites,
                    showGroup = showGroup,
                    nowNext = nowNext[channel.id],
                    nowMillis = nowMillis,
                    onPlay = { onPlay(channels, index) },
                    onToggleFavorite = { onToggleFavorite(channel) },
                )
            }
        }
    }
}

/** Lo que el foco tiene que quedarse en un grupo para que se carguen sus canales. */
private const val GROUP_OPEN_DELAY_MS = 150L
