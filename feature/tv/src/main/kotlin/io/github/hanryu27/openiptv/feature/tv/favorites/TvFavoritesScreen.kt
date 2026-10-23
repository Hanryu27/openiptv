package io.github.hanryu27.openiptv.feature.tv.favorites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.domain.viewmodel.FavoritesViewModel
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.components.TvChannelRow

/** Favoritos reordenables con los botones subir y bajar de cada fila. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvFavoritesScreen(
    onOpenPlayer: () -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nowNext by viewModel.nowNext.collectAsStateWithLifecycle()
    val nowMillis by rememberMinuteClock()
    val channels = state.channels
    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.tv_favorites_title), style = MaterialTheme.typography.headlineMedium)
        when {
            channels == null -> Unit
            channels.isEmpty() ->
                Text(
                    stringResource(R.string.tv_favorites_empty),
                    style = MaterialTheme.typography.bodyLarge,
                )
            else ->
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                        TvChannelRow(
                            channel = channel,
                            isFavorite = true,
                            showGroup = true,
                            nowNext = nowNext[channel.id],
                            nowMillis = nowMillis,
                            onPlay = {
                                viewModel.play(index)
                                onOpenPlayer()
                            },
                            onToggleFavorite = { viewModel.remove(channel) },
                            actions = {
                                IconButton(onClick = { viewModel.move(index, index - 1) }, enabled = index > 0) {
                                    Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.tv_favorites_move_up))
                                }
                                IconButton(
                                    onClick = { viewModel.move(index, index + 1) },
                                    enabled =
                                        index < channels.lastIndex,
                                ) {
                                    Icon(
                                        Icons.Filled.KeyboardArrowDown,
                                        stringResource(R.string.tv_favorites_move_down),
                                    )
                                }
                            },
                        )
                    }
                }
        }
    }
}
