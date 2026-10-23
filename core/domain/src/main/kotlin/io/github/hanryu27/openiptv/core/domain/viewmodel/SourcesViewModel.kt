package io.github.hanryu27.openiptv.core.domain.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.DeleteSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGuideBusyUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSourcesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.RefreshGuideUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.RefreshSourceUseCase
import io.github.hanryu27.openiptv.core.model.Source
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SourcesUiState(
    val loaded: Boolean = false,
    val sources: List<Source> = emptyList(),
    /** Fuentes que se están descargando ahora mismo. */
    val refreshing: Set<Long> = emptySet(),
    /** Fuentes cuya guía se está importando en segundo plano. */
    val guideBusy: Set<Long> = emptySet(),
)

@HiltViewModel
class SourcesViewModel
    @Inject
    constructor(
        observeSources: ObserveSourcesUseCase,
        observeGuideBusy: ObserveGuideBusyUseCase,
        private val refreshSource: RefreshSourceUseCase,
        private val refreshGuide: RefreshGuideUseCase,
        private val deleteSource: DeleteSourceUseCase,
    ) : ViewModel() {
        private val refreshing = MutableStateFlow<Set<Long>>(emptySet())

        val state: StateFlow<SourcesUiState> =
            combine(observeSources(), refreshing, observeGuideBusy()) { sources, busy, guides ->
                SourcesUiState(loaded = true, sources = sources, refreshing = busy, guideBusy = guides)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SourcesUiState())

        /** El resultado (fecha o error) queda anotado en la propia fuente, que la pantalla ya observa. */
        fun refresh(id: Long) {
            if (id in refreshing.value) return
            refreshing.update { it + id }
            viewModelScope.launch {
                try {
                    refreshSource(id)
                } finally {
                    refreshing.update { it - id }
                }
            }
        }

        /** Importa de nuevo la guía de la fuente, sin tocar su lista de canales. */
        fun refreshGuide(id: Long) {
            viewModelScope.launch { refreshGuide.invoke(id) }
        }

        fun refreshAll() = state.value.sources.forEach { refresh(it.id) }

        fun delete(id: Long) {
            viewModelScope.launch { deleteSource(id) }
        }
    }

internal const val STOP_TIMEOUT_MS = 5_000L
