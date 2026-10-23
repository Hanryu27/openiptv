package io.github.hanryu27.openiptv.feature.tv.recents

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.domain.viewmodel.RecentsViewModel
import io.github.hanryu27.openiptv.core.model.ref
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.components.TvChannelRow

/** Los últimos 20 canales reproducidos (REQ-CH-05). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvRecentsScreen(
    onOpenPlayer: () -> Unit,
    viewModel: RecentsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nowNext by viewModel.nowNext.collectAsStateWithLifecycle()
    val nowMillis by rememberMinuteClock()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val channels = state.channels
    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.tv_recents_title), style = MaterialTheme.typography.headlineMedium)
        when {
            channels == null -> Unit
            channels.isEmpty() ->
                Text(
                    stringResource(R.string.tv_recents_empty),
                    style = MaterialTheme.typography.bodyLarge,
                )
            else ->
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                        TvChannelRow(
                            channel = channel,
                            isFavorite = channel.ref in favorites,
                            showGroup = true,
                            nowNext = nowNext[channel.id],
                            nowMillis = nowMillis,
                            onPlay = {
                                viewModel.play(index)
                                onOpenPlayer()
                            },
                            onToggleFavorite = { viewModel.toggleFavorite(channel) },
                        )
                    }
                }
        }
    }
}
