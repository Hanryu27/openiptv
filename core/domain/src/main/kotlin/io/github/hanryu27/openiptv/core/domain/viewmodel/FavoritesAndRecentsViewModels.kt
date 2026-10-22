package io.github.hanryu27.openiptv.core.domain.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoriteRefsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoritesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveRecentsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ReorderFavoritesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ToggleFavoriteUseCase
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelRef
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Lista de canales; `null` mientras carga. */
data class ChannelListState(
    val channels: List<Channel>? = null,
)

@HiltViewModel
class FavoritesViewModel
    @Inject
    constructor(
        observeFavorites: ObserveFavoritesUseCase,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val reorderFavorites: ReorderFavoritesUseCase,
        private val playChannels: PlayChannelsUseCase,
    ) : ViewModel() {
        val state: StateFlow<ChannelListState> =
            observeFavorites()
                .map { ChannelListState(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ChannelListState())

        fun remove(channel: Channel) {
            viewModelScope.launch { toggleFavorite(channel) }
        }

        fun move(
            from: Int,
            to: Int,
        ) {
            val current = state.value.channels ?: return
            viewModelScope.launch { reorderFavorites(current, from, to) }
        }

        fun play(index: Int) {
            val current = state.value.channels ?: return
            viewModelScope.launch { playChannels(current, index) }
        }
    }

@HiltViewModel
class RecentsViewModel
    @Inject
    constructor(
        observeRecents: ObserveRecentsUseCase,
        observeFavoriteRefs: ObserveFavoriteRefsUseCase,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val playChannels: PlayChannelsUseCase,
    ) : ViewModel() {
        val state: StateFlow<ChannelListState> =
            observeRecents()
                .map { ChannelListState(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ChannelListState())

        val favorites: StateFlow<Set<ChannelRef>> =
            observeFavoriteRefs()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

        fun toggleFavorite(channel: Channel) {
            viewModelScope.launch { toggleFavorite.invoke(channel) }
        }

        fun play(index: Int) {
            val current = state.value.channels ?: return
            viewModelScope.launch { playChannels(current, index) }
        }
    }
