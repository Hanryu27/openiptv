package io.github.hanryu27.openiptv.core.domain.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoriteRefsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoritesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveNowNextUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveRecentsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ReorderFavoritesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ToggleFavoriteUseCase
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelRef
import io.github.hanryu27.openiptv.core.model.NowNext
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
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
        observeNowNext: ObserveNowNextUseCase,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val reorderFavorites: ReorderFavoritesUseCase,
        private val playChannels: PlayChannelsUseCase,
    ) : ViewModel() {
        val state: StateFlow<ChannelListState> =
            observeFavorites()
                .map { ChannelListState(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ChannelListState())

        val nowNext: StateFlow<Map<Long, NowNext>> = nowNextOf(state, observeNowNext)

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
        observeNowNext: ObserveNowNextUseCase,
        observeFavoriteRefs: ObserveFavoriteRefsUseCase,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val playChannels: PlayChannelsUseCase,
    ) : ViewModel() {
        val state: StateFlow<ChannelListState> =
            observeRecents()
                .map { ChannelListState(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ChannelListState())

        val nowNext: StateFlow<Map<Long, NowNext>> = nowNextOf(state, observeNowNext)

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

/** «Ahora» y «a continuación» de los canales de una lista; vacío mientras la lista carga. */
@OptIn(ExperimentalCoroutinesApi::class)
private fun ViewModel.nowNextOf(
    list: StateFlow<ChannelListState>,
    observeNowNext: ObserveNowNextUseCase,
): StateFlow<Map<Long, NowNext>> =
    list
        .map { it.channels.orEmpty() }
        .distinctUntilChanged()
        .flatMapLatest { observeNowNext(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())
