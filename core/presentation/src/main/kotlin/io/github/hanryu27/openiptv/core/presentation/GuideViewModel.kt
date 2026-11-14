package io.github.hanryu27.openiptv.core.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.GetProgrammesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoritesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGroupChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGroupsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGuideVersionUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSelectedSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSourcesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayCatchupUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayChannelsUseCase
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import io.github.hanryu27.openiptv.core.model.EpgProgramme
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Qué canales muestra la rejilla de la guía. */
sealed interface GuideScope {
    /** Los favoritos, en su orden. */
    data object Favorites : GuideScope

    data class Group(
        val title: String,
    ) : GuideScope
}

data class GuideUiState(
    /** Grupos visibles de la fuente activa; `null` mientras cargan. */
    val groups: List<ChannelGroup>? = null,
    val hasFavorites: Boolean = false,
    /** El ámbito en pantalla; `null` si no hay ni favoritos ni grupos. */
    val scope: GuideScope? = null,
    /** Canales del ámbito; `null` mientras cargan. */
    val channels: List<Channel>? = null,
)

private data class Selection(
    val groups: List<ChannelGroup>,
    val favorites: List<Channel>,
    val scope: GuideScope?,
)

/**
 * Rejilla de la guía (REQ-EPG-06): un ámbito (favoritos o un grupo) de la fuente activa y, por canal, sus programas
 * en el intervalo que la pantalla pida. Sin ámbito elegido, empieza por los favoritos si los hay y si no por el
 * primer grupo visible.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GuideViewModel
    @Inject
    constructor(
        observeSources: ObserveSourcesUseCase,
        observeSelectedSource: ObserveSelectedSourceUseCase,
        observeGroups: ObserveGroupsUseCase,
        observeGroupChannels: ObserveGroupChannelsUseCase,
        observeFavorites: ObserveFavoritesUseCase,
        observeGuideVersion: ObserveGuideVersionUseCase,
        private val getProgrammes: GetProgrammesUseCase,
        private val playChannels: PlayChannelsUseCase,
        private val playCatchup: PlayCatchupUseCase,
    ) : ViewModel() {
        private val chosen = MutableStateFlow<GuideScope?>(null)

        private val selected: Flow<Long?> =
            combine(observeSources(), observeSelectedSource()) { sources, id ->
                id?.takeIf { wanted -> sources.any { it.id == wanted } }
            }.distinctUntilChanged()

        private val groups: Flow<List<ChannelGroup>> =
            selected.flatMapLatest { observeGroups(it) }.map { list -> list.filterNot { it.hidden } }

        /** Los favoritos de la fuente activa (o de todas si no hay una elegida). */
        private val favorites: Flow<List<Channel>> =
            combine(observeFavorites(), selected) { all, id -> all.filter { id == null || it.sourceId == id } }

        /**
         * Grupos, favoritos y ámbito salen de la misma emisión: si el estado los combinara por separado, al ocultar el
         * grupo elegido podría salir un instante la lista sin ese grupo y el ámbito todavía en él.
         */
        private val selection: Flow<Selection> =
            combine(chosen, groups, favorites) { choice, visible, favs ->
                val current =
                    when {
                        choice is GuideScope.Group && visible.any { it.title == choice.title } -> choice
                        choice is GuideScope.Favorites && favs.isNotEmpty() -> choice
                        favs.isNotEmpty() -> GuideScope.Favorites
                        else -> visible.firstOrNull()?.let { GuideScope.Group(it.title) }
                    }
                Selection(visible, favs, current)
            }

        private val scope: Flow<GuideScope?> = selection.map { it.scope }.distinctUntilChanged()

        private val channels: Flow<List<Channel>?> =
            combine(scope, selected) { current, id -> current to id }
                .flatMapLatest { (current, id) ->
                    when (current) {
                        null -> flowOf(emptyList())
                        GuideScope.Favorites -> favorites
                        is GuideScope.Group -> observeGroupChannels(id, current.title)
                    }
                }

        val state: StateFlow<GuideUiState> =
            combine(selection, channels) { current, list ->
                GuideUiState(current.groups, current.favorites.isNotEmpty(), current.scope, list)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), GuideUiState())

        /** Cambia cuando llega una guía nueva; las filas que ya cargaron sus programas deben volver a pedirlos. */
        val guideVersion: StateFlow<Long?> =
            observeGuideVersion().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

        fun select(scope: GuideScope) {
            chosen.value = scope
        }

        /** Programas de [channel] que tocan `[fromMillis, toMillis)`. */
        suspend fun programmes(
            channel: Channel,
            fromMillis: Long,
            toMillis: Long,
        ): List<EpgProgramme> = getProgrammes(channel, fromMillis, toMillis)

        /** Reproduce desde el principio un programa pasado de [channel] (REQ-PLAY-09). */
        fun playCatchup(
            channel: Channel,
            programme: EpgProgramme,
        ) = playCatchup.invoke(channel, programme)

        /** Reproduce `channels[index]`; la lista de la rejilla pasa a ser la cola de zapping. */
        fun play(
            channels: List<Channel>,
            index: Int,
        ) {
            viewModelScope.launch { playChannels(channels, index) }
        }
    }
