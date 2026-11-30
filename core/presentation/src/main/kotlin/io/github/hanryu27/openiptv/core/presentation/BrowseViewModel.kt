package io.github.hanryu27.openiptv.core.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.CinemaGroupsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoriteRefsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGroupChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGroupsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveLiveChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveNowNextUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSelectedSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSourcesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SearchChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SelectSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SetGroupHiddenUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ToggleFavoriteUseCase
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import io.github.hanryu27.openiptv.core.model.ChannelRef
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.model.Source
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BrowseUiState(
    val sources: List<Source> = emptyList(),
    /** Fuente usada como filtro; `null` = todas. */
    val selectedSourceId: Long? = null,
    /** `null` mientras carga. */
    val groups: List<ChannelGroup>? = null,
    val openGroup: String? = null,
    val groupChannels: List<Channel> = emptyList(),
    val query: String = "",
    /** Resultados de la búsqueda, o `null` si no se está buscando. */
    val results: List<Channel>? = null,
    val favorites: Set<ChannelRef> = emptySet(),
    /** Títulos de grupo marcados para verse en Cine. */
    val cinemaTitles: Set<String> = emptySet(),
) {
    /** Hay canales que buscar: alguna fuente con grupos. Sin fuentes, cargando o con listas vacías, no. */
    val hasChannels: Boolean get() = !groups.isNullOrEmpty()

    /** Grupos en directo que se ven: ni ocultos ni de vídeo a la carta (D40). */
    val liveGroups: List<ChannelGroup>
        get() = groups.orEmpty().filter { !it.hidden && !it.isVod(cinemaTitles) }

    /** Canales de «Todos los canales», o `null` si no se ofrece: solo tiene sentido con más de un grupo en directo. */
    val allChannelsCount: Int?
        get() = liveGroups.takeIf { it.size > 1 }?.sumOf { it.channelCount }

    /** Lo abierto es «Todos los canales» y no un grupo. */
    val showingAllChannels: Boolean get() = openGroup == ALL_CHANNELS

    companion object {
        /** Valor de [openGroup] para «Todos los canales»; ningún título de grupo puede empezar por `\u0000`. */
        const val ALL_CHANNELS = "\u0000all"
    }
}

@Suppress("LongParameterList")
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class BrowseViewModel
    @Inject
    constructor(
        observeSources: ObserveSourcesUseCase,
        observeSelectedSource: ObserveSelectedSourceUseCase,
        observeGroups: ObserveGroupsUseCase,
        observeGroupChannels: ObserveGroupChannelsUseCase,
        observeLiveChannels: ObserveLiveChannelsUseCase,
        searchChannels: SearchChannelsUseCase,
        observeFavoriteRefs: ObserveFavoriteRefsUseCase,
        observeNowNext: ObserveNowNextUseCase,
        private val cinemaGroups: CinemaGroupsUseCase,
        private val selectSource: SelectSourceUseCase,
        private val setGroupHidden: SetGroupHiddenUseCase,
        private val toggleFavorite: ToggleFavoriteUseCase,
        private val playChannels: PlayChannelsUseCase,
    ) : ViewModel() {
        private val query = MutableStateFlow("")
        private val openGroup = MutableStateFlow<String?>(null)

        /**
         * Las fuentes y la elegida (`null` si ya no existe), calculadas de la misma lista: con dos suscripciones a
         * las fuentes, al borrar una podía salir un estado con la selección ya vacía y la fuente borrada aún en la
         * lista.
         */
        private val sourcesAndSelected: Flow<Pair<List<Source>, Long?>> =
            combine(observeSources(), observeSelectedSource()) { sources, id ->
                sources to id?.takeIf { wanted -> sources.any { it.id == wanted } }
            }.distinctUntilChanged()

        private val selected: Flow<Long?> = sourcesAndSelected.map { it.second }.distinctUntilChanged()

        // Compartido: lo usan el estado y «Todos los canales», y la consulta de grupos no debe repetirse.
        private val catalogue: Flow<BrowseUiState> =
            sourcesAndSelected
                .flatMapLatest { (sources, id) ->
                    combine(observeGroups(id), cinemaGroups.observe()) { groups, marked ->
                        BrowseUiState(
                            sources = sources,
                            selectedSourceId = id,
                            groups = groups,
                            cinemaTitles = marked.mapTo(HashSet()) { it.title },
                        )
                    }
                }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), replay = 1)

        /**
         * Títulos de los grupos de vídeo a la carta (D40), que «Todos los canales» deja fuera. Salen de los grupos ya
         * cargados: la consulta de grupos cuenta los canales de cada uno y es cara con listas grandes.
         */
        private val vodGroups: Flow<Set<String>> =
            catalogue
                .map { state ->
                    state.groups
                        .orEmpty()
                        .filter { it.isVod(state.cinemaTitles) }
                        .mapTo(HashSet()) { it.title }
                }.distinctUntilChanged()

        private val channels: Flow<Pair<String?, List<Channel>>> =
            combine(selected, openGroup) { id, group -> id to group }
                .flatMapLatest { (id, group) ->
                    when (group) {
                        null -> flowOf(null to emptyList())
                        BrowseUiState.ALL_CHANNELS ->
                            vodGroups.flatMapLatest { vod -> observeLiveChannels(id, vod) }.map { group to it }
                        else -> observeGroupChannels(id, group).map { group to it }
                    }
                }

        private val results: Flow<List<Channel>?> =
            combine(selected, query.debounce(SEARCH_DEBOUNCE_MS)) { id, text -> id to text }
                .flatMapLatest { (id, text) -> if (text.isBlank()) flowOf(null) else searchChannels(text, id) }

        val state: StateFlow<BrowseUiState> =
            combine(
                catalogue,
                channels,
                results,
                query,
                observeFavoriteRefs(),
            ) { base, (group, inGroup), found, text, favorites ->
                base.copy(
                    openGroup = group,
                    groupChannels = inGroup,
                    results = found,
                    query = text,
                    favorites = favorites,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), BrowseUiState())

        /** «Ahora» y «a continuación» de los canales que se muestran: el grupo abierto o los resultados de búsqueda. */
        val nowNext: StateFlow<Map<Long, NowNext>> =
            state
                .map { (it.results ?: it.groupChannels) }
                .distinctUntilChanged()
                .flatMapLatest { observeNowNext(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyMap())

        fun onQuery(text: String) {
            query.value = text
        }

        fun openGroup(title: String) {
            openGroup.value = title
        }

        /** Abre «Todos los canales»: los de todos los grupos en directo; la cola de zapping es esa lista entera. */
        fun openAllChannels() {
            openGroup.value = BrowseUiState.ALL_CHANNELS
        }

        fun closeGroup() {
            openGroup.value = null
        }

        fun selectSource(id: Long?) {
            openGroup.value = null
            viewModelScope.launch { selectSource.invoke(id) }
        }

        fun setGroupHidden(
            group: ChannelGroup,
            hidden: Boolean,
        ) {
            val sourceId = state.value.selectedSourceId
            viewModelScope.launch { setGroupHidden.invoke(sourceId, group.title, hidden) }
        }

        /** Muestra u oculta [group] en la pestaña Cine aunque sus URLs no sean de película (D40). */
        fun setGroupInCinema(
            group: ChannelGroup,
            shown: Boolean,
        ) {
            val sourceId = state.value.selectedSourceId
            viewModelScope.launch { cinemaGroups.set(sourceId, group.title, shown) }
        }

        fun toggleFavorite(channel: Channel) {
            viewModelScope.launch { toggleFavorite.invoke(channel) }
        }

        /** Reproduce `channels[index]`; la lista pasa a ser la cola de zapping. */
        fun play(
            channels: List<Channel>,
            index: Int,
        ) {
            viewModelScope.launch { playChannels(channels, index) }
        }

        private companion object {
            const val SEARCH_DEBOUNCE_MS = 150L
        }
    }
