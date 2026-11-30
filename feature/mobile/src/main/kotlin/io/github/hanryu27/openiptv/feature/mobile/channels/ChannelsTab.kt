package io.github.hanryu27.openiptv.feature.mobile.channels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.model.ref
import io.github.hanryu27.openiptv.core.presentation.BrowseUiState
import io.github.hanryu27.openiptv.core.presentation.BrowseViewModel
import io.github.hanryu27.openiptv.core.ui.components.ChannelRow
import io.github.hanryu27.openiptv.core.ui.components.EmptyState
import io.github.hanryu27.openiptv.core.ui.components.groupDisplayName
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.feature.mobile.R

/** Pestaña "Canales": grupos → canales, búsqueda, filtro por fuente y gestión de grupos ocultos. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsTab(
    onOpenPlayer: () -> Unit,
    onAddSource: () -> Unit,
    viewModel: BrowseViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nowNext by viewModel.nowNext.collectAsStateWithLifecycle()
    val nowMillis by rememberMinuteClock()
    var searching by rememberSaveable { mutableStateOf(false) }
    var managing by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = searching) {
        searching = false
        viewModel.onQuery("")
    }
    BackHandler(enabled = !searching && state.openGroup != null) { viewModel.closeGroup() }

    fun play(
        channels: List<Channel>,
        index: Int,
    ) {
        viewModel.play(channels, index)
        onOpenPlayer()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    when {
                        searching -> SearchField(state.query, viewModel::onQuery)
                        state.openGroup != null ->
                            Text(
                                if (state.showingAllChannels) {
                                    stringResource(R.string.channels_all)
                                } else {
                                    groupDisplayName(state.openGroup.orEmpty())
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        else -> Text(stringResource(R.string.channels_title))
                    }
                },
                navigationIcon = {
                    if (!searching && state.openGroup != null) {
                        IconButton(onClick = viewModel::closeGroup) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                        }
                    }
                },
                actions = {
                    if (searching) {
                        IconButton(onClick = {
                            searching = false
                            viewModel.onQuery("")
                        }) { Icon(Icons.Filled.Close, stringResource(R.string.channels_search_close)) }
                    } else {
                        if (state.hasChannels) {
                            IconButton(onClick = { searching = true }) {
                                Icon(Icons.Filled.Search, stringResource(R.string.channels_search))
                            }
                        }
                        if (state.openGroup == null && state.hasChannels) {
                            IconButton(onClick = { managing = !managing }) {
                                Icon(
                                    imageVector = if (managing) Icons.Outlined.Visibility else Icons.Outlined.Edit,
                                    contentDescription =
                                        stringResource(
                                            if (managing) {
                                                R.string.channels_manage_groups_done
                                            } else {
                                                R.string.channels_manage_groups
                                            },
                                        ),
                                )
                            }
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.sources.size > 1 && state.openGroup == null) {
                SourceFilter(state, viewModel::selectSource)
            }
            when {
                state.sources.isEmpty() && state.groups != null ->
                    EmptyState(
                        icon = Icons.Filled.Tv,
                        title = stringResource(R.string.channels_no_sources),
                        message = stringResource(R.string.channels_no_sources_message),
                        actionLabel = stringResource(R.string.channels_add_source),
                        onAction = onAddSource,
                    )
                state.groups == null -> Loading()
                // Hay fuentes pero ningún canal: la importación falló o falta la contraseña de una cuenta.
                !state.hasChannels && state.results == null ->
                    EmptyState(
                        icon = Icons.Filled.Tv,
                        title = stringResource(R.string.channels_no_channels),
                        message = stringResource(R.string.channels_no_channels_message),
                        actionLabel = stringResource(R.string.channels_open_sources),
                        onAction = onAddSource,
                    )
                state.results != null ->
                    ChannelList(
                        channels = state.results.orEmpty(),
                        state = state,
                        showGroup = true,
                        emptyTitle = stringResource(R.string.channels_no_results),
                        emptyMessage = stringResource(R.string.channels_no_results_message, state.query.trim()),
                        onPlay = ::play,
                        nowNext = nowNext,
                        nowMillis = nowMillis,
                        onToggleFavorite = viewModel::toggleFavorite,
                    )
                state.openGroup != null ->
                    ChannelList(
                        channels = state.groupChannels,
                        state = state,
                        emptyTitle = stringResource(R.string.channels_empty),
                        onPlay = ::play,
                        nowNext = nowNext,
                        nowMillis = nowMillis,
                        onToggleFavorite = viewModel::toggleFavorite,
                    )
                else ->
                    GroupList(
                        groups = state.groups.orEmpty(),
                        managing = managing,
                        allChannelsCount = state.allChannelsCount,
                        onOpenAll = viewModel::openAllChannels,
                        onOpen = viewModel::openGroup,
                        onToggleHidden = viewModel::setGroupHidden,
                        cinemaTitles = state.cinemaTitles,
                        onToggleCinema = viewModel::setGroupInCinema,
                    )
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    TextField(
        value = query,
        onValueChange = onQuery,
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        placeholder = { Text(stringResource(R.string.channels_search_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(),
        colors =
            TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            ),
    )
}

@Composable
private fun SourceFilter(
    state: BrowseUiState,
    onSelect: (Long?) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement =
            androidx.compose.foundation.layout.Arrangement
                .spacedBy(8.dp),
    ) {
        item {
            FilterChip(
                selected = state.selectedSourceId == null,
                onClick = { onSelect(null) },
                label = { Text(stringResource(R.string.channels_all_sources)) },
            )
        }
        items(state.sources, key = { it.id }) { source ->
            FilterChip(
                selected = state.selectedSourceId == source.id,
                onClick = { onSelect(source.id) },
                label = { Text(source.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
        }
    }
}

@Composable
private fun Loading() {
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun GroupList(
    groups: List<ChannelGroup>,
    managing: Boolean,
    allChannelsCount: Int?,
    onOpenAll: () -> Unit,
    onOpen: (String) -> Unit,
    onToggleHidden: (ChannelGroup, Boolean) -> Unit,
    cinemaTitles: Set<String>,
    onToggleCinema: (ChannelGroup, Boolean) -> Unit,
) {
    val visible = if (managing) groups else groups.filterNot { it.hidden }
    if (visible.isEmpty()) {
        EmptyState(
            icon = Icons.Filled.VisibilityOff,
            title = stringResource(R.string.channels_all_hidden),
            message = stringResource(R.string.channels_all_hidden_message),
        )
        return
    }
    // Los grupos de vídeo a la carta van al final, plegados bajo «Canales VOD» (se despliegan solos al gestionarlos).
    val (vod, live) = visible.partition { it.isVod(cinemaTitles) }
    var vodOpen by rememberSaveable { mutableStateOf(false) }
    val showVod = vodOpen || managing
    LazyColumn(Modifier.fillMaxSize()) {
        // «Todos los canales»: los de todos los grupos en directo; no se gestiona (no se oculta ni va a VOD).
        if (allChannelsCount != null && !managing) {
            item(key = "all-channels") {
                ListItem(
                    modifier = Modifier.clickable(onClick = onOpenAll),
                    headlineContent = { Text(stringResource(R.string.channels_all)) },
                    supportingContent = {
                        Text(pluralStringResource(R.plurals.channels_group_count, allChannelsCount, allChannelsCount))
                    },
                )
            }
        }
        items(live, key = { "${it.sourceId}/${it.title}" }) { group ->
            GroupRow(group, managing, cinemaTitles, onOpen, onToggleHidden, onToggleCinema)
        }
        if (vod.isNotEmpty()) {
            item(key = "vod-header") {
                ListItem(
                    modifier = Modifier.clickable(enabled = !managing) { vodOpen = !vodOpen },
                    headlineContent = { Text(stringResource(R.string.channels_vod_section)) },
                    supportingContent = {
                        Text(pluralStringResource(R.plurals.channels_vod_group_count, vod.size, vod.size))
                    },
                    trailingContent = {
                        Icon(
                            if (showVod) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription =
                                stringResource(
                                    if (showVod) R.string.channels_vod_collapse else R.string.channels_vod_expand,
                                ),
                        )
                    },
                )
            }
            if (showVod) {
                items(vod, key = { "${it.sourceId}/${it.title}" }) { group ->
                    GroupRow(group, managing, cinemaTitles, onOpen, onToggleHidden, onToggleCinema)
                }
            }
        }
    }
}

@Composable
private fun GroupRow(
    group: ChannelGroup,
    managing: Boolean,
    cinemaTitles: Set<String>,
    onOpen: (String) -> Unit,
    onToggleHidden: (ChannelGroup, Boolean) -> Unit,
    onToggleCinema: (ChannelGroup, Boolean) -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(enabled = !managing) { onOpen(group.title) },
        headlineContent = {
            Text(
                groupDisplayName(group.title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Text(pluralStringResource(R.plurals.channels_group_count, group.channelCount, group.channelCount))
        },
        trailingContent =
            if (managing) {
                {
                    Row {
                        val inCinema = group.title in cinemaTitles
                        IconButton(onClick = { onToggleCinema(group, !inCinema) }) {
                            Icon(
                                imageVector = Icons.Filled.Movie,
                                contentDescription =
                                    stringResource(
                                        if (inCinema) R.string.channels_remove_cinema else R.string.channels_add_cinema,
                                    ),
                                tint =
                                    if (inCinema || group.videoCount > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                            )
                        }
                        IconButton(onClick = { onToggleHidden(group, !group.hidden) }) {
                            Icon(
                                imageVector =
                                    if (group.hidden) Icons.Filled.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription =
                                    stringResource(
                                        if (group.hidden) {
                                            R.string.channels_show_group
                                        } else {
                                            R.string.channels_hide_group
                                        },
                                    ),
                            )
                        }
                    }
                }
            } else {
                null
            },
        colors =
            if (group.hidden) {
                ListItemDefaults.colors(headlineColor = MaterialTheme.colorScheme.outline)
            } else {
                ListItemDefaults.colors()
            },
    )
}

@Composable
private fun ChannelList(
    channels: List<Channel>,
    state: BrowseUiState,
    emptyTitle: String,
    nowNext: Map<Long, NowNext>,
    nowMillis: Long,
    onPlay: (List<Channel>, Int) -> Unit,
    onToggleFavorite: (Channel) -> Unit,
    modifier: Modifier = Modifier,
    emptyMessage: String? = null,
    showGroup: Boolean = false,
) {
    if (channels.isEmpty()) {
        EmptyState(icon = Icons.Filled.SearchOff, title = emptyTitle, message = emptyMessage, modifier = modifier)
        return
    }
    LazyColumn(modifier.fillMaxSize()) {
        itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
            ChannelRow(
                channel = channel,
                isFavorite = channel.ref in state.favorites,
                showGroup = showGroup,
                nowNext = nowNext[channel.id],
                nowMillis = nowMillis,
                onClick = { onPlay(channels, index) },
                onToggleFavorite = { onToggleFavorite(channel) },
            )
        }
    }
}
