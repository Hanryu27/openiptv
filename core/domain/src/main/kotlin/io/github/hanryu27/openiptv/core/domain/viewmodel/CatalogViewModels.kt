package io.github.hanryu27.openiptv.core.domain.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.CinemaGroupsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.LoadCatalogUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.LoadListVideosUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSelectedSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSourcesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayVodUseCase
import io.github.hanryu27.openiptv.core.model.CatalogCategory
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.Episode
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.ListEpisode
import io.github.hanryu27.openiptv.core.model.Movie
import io.github.hanryu27.openiptv.core.model.MovieDetail
import io.github.hanryu27.openiptv.core.model.SeriesDetail
import io.github.hanryu27.openiptv.core.model.SeriesSummary
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.VodKind
import io.github.hanryu27.openiptv.core.model.VodRequest
import io.github.hanryu27.openiptv.core.model.normalizeForSearch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Una tarjeta del catálogo, sea película o serie. */
data class CatalogItem(
    val id: Long,
    val title: String,
    val imageUrl: String?,
    /** Valoración o género, lo que haya, para la segunda línea. */
    val subtitle: String?,
    /** Extensión del contenedor de una película (`mkv`...), para reproducirla sin esperar a su ficha. */
    val extension: String? = null,
    /** Episodios de una serie de lista M3U (D41); `null` en el resto. */
    val episodes: Int? = null,
)

data class CatalogUiState(
    /** Cuentas Xtream disponibles. */
    val accounts: List<Source> = emptyList(),
    val accountId: Long? = null,
    val kind: CatalogKind = CatalogKind.MOVIES,
    /** `null` mientras cargan. */
    val categories: List<CatalogCategory>? = null,
    /** Categoría abierta; `null` = todas. */
    val categoryId: String? = null,
    /** Títulos de la categoría abierta, ya filtrados por [query]; `null` mientras cargan. */
    val items: List<CatalogItem>? = null,
    val query: String = "",
    val loading: Boolean = false,
    val error: ImportError? = null,
) {
    /** `true` si la fuente elegida es una lista M3U: sus títulos se reproducen directamente, sin ficha (D40). */
    val isList: Boolean
        get() = accounts.firstOrNull { it.id == accountId }?.type?.let { it != SourceType.XTREAM } ?: false
}

/**
 * Pantalla de películas o series (F4b): cuentas Xtream, con su catálogo, y listas M3U que traen vídeos a la carta en
 * sus grupos (D40). Elige la fuente (la activa si sirve y, si no, la primera), abre la primera categoría y carga bajo
 * demanda; la búsqueda filtra en memoria lo ya cargado.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CatalogViewModel
    @Inject
    constructor(
        observeSources: ObserveSourcesUseCase,
        observeSelectedSource: ObserveSelectedSourceUseCase,
        private val load: LoadCatalogUseCase,
        private val listVideos: LoadListVideosUseCase,
        cinemaGroups: CinemaGroupsUseCase,
        private val playChannels: PlayChannelsUseCase,
    ) : ViewModel() {
        private data class Choice(
            val kind: CatalogKind,
            val accountId: Long?,
            val categoryId: String?,
            val allCategories: Boolean,
        )

        private val choice = MutableStateFlow(Choice(CatalogKind.MOVIES, null, null, false))
        private val query = MutableStateFlow("")
        private val retry = MutableStateFlow(0)

        /** Cuentas Xtream y listas con vídeos a la carta; se recalcula al cambiar las fuentes o los grupos marcados. */
        private val accounts: Flow<List<Source>> =
            combine(observeSources(), cinemaGroups.observe()) { list, _ -> list }.map { list ->
                val withVideos = listVideos.sources()
                list.filter { it.type == SourceType.XTREAM || it.id in withVideos }
            }

        /** Canales de lo que se muestra, para reproducirlos como cola; solo en listas. */
        private var listChannels: Map<Long, Channel> = emptyMap()

        /** (cuenta efectiva, cuentas) a partir de lo elegido, la fuente activa y las que existen. */
        private val account: Flow<Pair<Long?, List<Source>>> =
            combine(accounts, choice, observeSelectedSource()) { list, picked, active ->
                val id =
                    listOfNotNull(picked.accountId, active)
                        .firstOrNull { wanted -> list.any { it.id == wanted } }
                        ?: list.firstOrNull()?.id
                id to list
            }

        private val loaded: Flow<CatalogUiState> =
            combine(account, choice, retry) { (id, list), picked, _ -> Triple(id, list, picked) }
                .flatMapLatest { (id, list, picked) ->
                    flow {
                        val base = CatalogUiState(accounts = list, accountId = id, kind = picked.kind)
                        if (id == null) {
                            emit(base.copy(categories = emptyList(), items = emptyList()))
                            return@flow
                        }
                        emit(base.copy(loading = true, categoryId = picked.categoryId))
                        emit(fetch(id, picked, base, list.firstOrNull { it.id == id }?.type))
                    }
                }

        private suspend fun fetch(
            id: Long,
            picked: Choice,
            base: CatalogUiState,
            type: SourceType?,
        ): CatalogUiState =
            try {
                if (type != null && type != SourceType.XTREAM) return fetchList(id, picked, base)
                val categories = load.categories(id, picked.kind)
                val categoryId =
                    when {
                        picked.allCategories -> null
                        picked.categoryId != null && categories.any { it.id == picked.categoryId } -> picked.categoryId
                        else -> categories.firstOrNull()?.id
                    }
                val items =
                    if (picked.kind == CatalogKind.MOVIES) {
                        load.movies(id, categoryId).map { it.toItem() }
                    } else {
                        load.series(id, categoryId).map { it.toItem() }
                    }
                base.copy(categories = categories, categoryId = categoryId, items = items)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ImportException) {
                base.copy(categories = emptyList(), items = emptyList(), error = e.error)
            }

        private suspend fun fetchList(
            id: Long,
            picked: Choice,
            base: CatalogUiState,
        ): CatalogUiState {
            val categories = listVideos.categories(id, picked.kind)
            val categoryId =
                when {
                    picked.allCategories -> null
                    picked.categoryId != null && categories.any { it.id == picked.categoryId } -> picked.categoryId
                    else -> categories.firstOrNull()?.id
                }
            val items =
                if (picked.kind == CatalogKind.SERIES) {
                    listVideos.series(id, categoryId).map {
                        CatalogItem(it.firstChannelId, it.title, it.logoUrl, null, episodes = it.episodeCount)
                    }
                } else {
                    val channels = listVideos.channels(id, picked.kind, categoryId)
                    listChannels = channels.associateBy { it.id }
                    channels.map { CatalogItem(it.id, it.name, it.logoUrl, null) }
                }
            return base.copy(categories = categories, categoryId = categoryId, items = items)
        }

        /** Reproduce una película de una lista; la cola son las que se ven ahora, para pasar al siguiente. */
        fun playListed(item: CatalogItem) {
            val shown =
                state.value.items
                    .orEmpty()
                    .mapNotNull { listChannels[it.id] }
            val index = shown.indexOfFirst { it.id == item.id }.takeIf { it >= 0 } ?: return
            viewModelScope.launch { playChannels(shown, index) }
        }

        val state: StateFlow<CatalogUiState> =
            combine(loaded, query) { current, text ->
                val needle = text.normalizeForSearch()
                if (needle.isEmpty()) {
                    current.copy(query = text)
                } else {
                    current.copy(
                        query = text,
                        items = current.items?.filter { it.title.normalizeForSearch().contains(needle) },
                    )
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CatalogUiState(loading = true))

        fun setKind(kind: CatalogKind) {
            choice.update { it.copy(kind = kind, categoryId = null, allCategories = false) }
            query.value = ""
        }

        fun selectAccount(id: Long) {
            choice.update { it.copy(accountId = id, categoryId = null, allCategories = false) }
        }

        /** Abre [categoryId], o todos los títulos si es `null`. */
        fun selectCategory(categoryId: String?) {
            choice.update { it.copy(categoryId = categoryId, allCategories = categoryId == null) }
        }

        fun onQuery(text: String) {
            query.value = text
        }

        /** Vuelve a pedir el catálogo al servidor, olvidando lo recordado. */
        fun reload() {
            load.reload()
            retry.update { it + 1 }
        }

        private fun Movie.toItem() = CatalogItem(id, title, posterUrl, rating?.let { "★ $it" }, extension)

        private fun SeriesSummary.toItem() = CatalogItem(id, title, coverUrl, genre)
    }

data class MovieDetailState(
    val loading: Boolean = true,
    val detail: MovieDetail? = null,
    val error: ImportError? = null,
)

/** Ficha de una película (REQ-XT-02): se muestra ya con lo que se sabe y se completa al llegar la ficha. */
@HiltViewModel
class MovieDetailViewModel
    @Inject
    constructor(
        private val load: LoadCatalogUseCase,
        private val playVod: PlayVodUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow(MovieDetailState())
        val state: StateFlow<MovieDetailState> = _state
        private var sourceId: Long? = null
        private var started = false

        /** [movie] es lo que ya sabía la lista (al menos el id); solo actúa la primera vez. */
        fun start(
            sourceId: Long,
            movie: Movie,
        ) {
            if (started) return
            started = true
            this.sourceId = sourceId
            _state.value = MovieDetailState(detail = stub(movie))
            viewModelScope.launch {
                _state.value =
                    try {
                        MovieDetailState(loading = false, detail = load.movieDetail(sourceId, movie))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ImportException) {
                        // Sin ficha todavía se puede ver la película: el fallo solo se anota.
                        MovieDetailState(loading = false, detail = stub(movie), error = e.error)
                    }
            }
        }

        fun play() {
            val id = sourceId ?: return
            val movie = _state.value.detail?.movie ?: return
            playVod(listOf(VodRequest(id, VodKind.MOVIE, movie.id, movie.extension, movie.title, movie.posterUrl)), 0)
        }

        private fun stub(movie: Movie) = MovieDetail(movie, null, null, null, null, null, null, null)
    }

data class SeriesDetailState(
    val loading: Boolean = true,
    val detail: SeriesDetail? = null,
    val season: Int? = null,
    val error: ImportError? = null,
)

/** Ficha de una serie (REQ-XT-03): temporadas y episodios; al elegir un episodio, los siguientes quedan en cola. */
@HiltViewModel
class SeriesDetailViewModel
    @Inject
    constructor(
        private val load: LoadCatalogUseCase,
        private val playVod: PlayVodUseCase,
        private val listVideos: LoadListVideosUseCase,
        private val playChannels: PlayChannelsUseCase,
    ) : ViewModel() {
        /** Episodios de una serie de lista M3U, que se reproducen como canales (D41); vacío en una cuenta Xtream. */
        private var listEpisodes: List<ListEpisode> = emptyList()

        private val _state = MutableStateFlow(SeriesDetailState())
        val state: StateFlow<SeriesDetailState> = _state
        private var sourceId: Long? = null
        private var started = false

        fun start(
            sourceId: Long,
            series: SeriesSummary,
        ) {
            if (started) return
            started = true
            this.sourceId = sourceId
            _state.value = SeriesDetailState(detail = SeriesDetail(series, null, emptyList()))
            viewModelScope.launch {
                if (listVideos.isList(sourceId)) {
                    listEpisodes = listVideos.episodes(sourceId, series.id)
                    val detail = SeriesDetail(series, null, listEpisodes.map { it.toEpisode() })
                    _state.value =
                        SeriesDetailState(loading = false, detail = detail, season = detail.seasons.firstOrNull())
                    return@launch
                }
                _state.value =
                    try {
                        val detail = load.seriesDetail(sourceId, series)
                        SeriesDetailState(loading = false, detail = detail, season = detail.seasons.firstOrNull())
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: ImportException) {
                        SeriesDetailState(loading = false, detail = _state.value.detail, error = e.error)
                    }
            }
        }

        fun selectSeason(season: Int) {
            _state.update { it.copy(season = season) }
        }

        /** Reproduce [episode]; la cola son todos los episodios de la serie, para pasar de uno a otro. */
        fun play(episode: Episode) {
            val id = sourceId ?: return
            val detail = _state.value.detail ?: return
            if (listEpisodes.isNotEmpty()) {
                val index = listEpisodes.indexOfFirst { it.channel.id == episode.id }.takeIf { it >= 0 } ?: return
                viewModelScope.launch { playChannels(listEpisodes.map { it.channel }, index) }
                return
            }
            val all = detail.episodes
            val index = all.indexOfFirst { it.id == episode.id }.takeIf { it >= 0 } ?: return
            playVod(
                all.map { it.toRequest(id, detail.series) },
                index,
            )
        }

        private fun ListEpisode.toEpisode() =
            Episode(channel.id, season, number, title, null, null, channel.logoUrl, null)

        private fun Episode.toRequest(
            sourceId: Long,
            series: SeriesSummary,
        ) = VodRequest(
            sourceId = sourceId,
            kind = VodKind.EPISODE,
            id = id,
            extension = extension,
            title = episodeTitle(series.title, this),
            artworkUrl = imageUrl ?: series.coverUrl,
        )
    }

/** «Serie · S01E02 · Título», el nombre que se muestra al reproducir un episodio. */
fun episodeTitle(
    series: String,
    episode: Episode,
): String {
    val code = "S%02dE%02d".format(episode.season, episode.number)
    return listOf(series, code, episode.title).filter { it.isNotBlank() }.joinToString(" · ")
}
