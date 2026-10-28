package io.github.hanryu27.openiptv.feature.mobile.favorites

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.domain.viewmodel.FavoritesViewModel
import io.github.hanryu27.openiptv.core.ui.components.ChannelRow
import io.github.hanryu27.openiptv.core.ui.components.EmptyState
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.feature.mobile.R

/** Favoritos reordenables con los botones subir/bajar (REQ-CH-04). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesTab(
    onOpenPlayer: () -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nowNext by viewModel.nowNext.collectAsStateWithLifecycle()
    val nowMillis by rememberMinuteClock()
    val channels = state.channels

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.favorites_title)) }) }) { padding ->
        when {
            channels == null -> Unit
            channels.isEmpty() ->
                EmptyState(
                    icon = Icons.Filled.StarBorder,
                    title = stringResource(R.string.favorites_empty),
                    message = stringResource(R.string.favorites_empty_message),
                    modifier = Modifier.padding(padding),
                )
            else ->
                LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                    itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                        ChannelRow(
                            channel = channel,
                            isFavorite = true,
                            showGroup = true,
                            nowNext = nowNext[channel.id],
                            nowMillis = nowMillis,
                            onClick = {
                                viewModel.play(index)
                                onOpenPlayer()
                            },
                            onToggleFavorite = { viewModel.remove(channel) },
                            trailing = {
                                IconButton(onClick = { viewModel.move(index, index - 1) }, enabled = index > 0) {
                                    Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.favorites_move_up))
                                }
                                IconButton(
                                    onClick = { viewModel.move(index, index + 1) },
                                    enabled =
                                        index < channels.lastIndex,
                                ) {
                                    Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.favorites_move_down))
                                }
                            },
                        )
                    }
                }
        }
    }
}
