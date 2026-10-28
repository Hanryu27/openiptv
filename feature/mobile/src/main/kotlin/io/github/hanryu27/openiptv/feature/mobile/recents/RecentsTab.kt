package io.github.hanryu27.openiptv.feature.mobile.recents

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.domain.viewmodel.RecentsViewModel
import io.github.hanryu27.openiptv.core.model.ref
import io.github.hanryu27.openiptv.core.ui.components.ChannelRow
import io.github.hanryu27.openiptv.core.ui.components.EmptyState
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.feature.mobile.R

/** Los últimos 20 canales reproducidos (REQ-CH-05). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecentsTab(
    onOpenPlayer: () -> Unit,
    viewModel: RecentsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val nowNext by viewModel.nowNext.collectAsStateWithLifecycle()
    val nowMillis by rememberMinuteClock()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val channels = state.channels

    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.recents_title)) }) }) { padding ->
        when {
            channels == null -> Unit
            channels.isEmpty() ->
                EmptyState(
                    icon = Icons.Filled.History,
                    title = stringResource(R.string.recents_empty),
                    message = stringResource(R.string.recents_empty_message),
                    modifier = Modifier.padding(padding),
                )
            else ->
                LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                    itemsIndexed(channels, key = { _, channel -> channel.id }) { index, channel ->
                        ChannelRow(
                            channel = channel,
                            isFavorite = channel.ref in favorites,
                            showGroup = true,
                            nowNext = nowNext[channel.id],
                            nowMillis = nowMillis,
                            onClick = {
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
