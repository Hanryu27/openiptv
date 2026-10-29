package io.github.hanryu27.openiptv.feature.tv.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.domain.viewmodel.CatalogItem
import io.github.hanryu27.openiptv.core.domain.viewmodel.MovieDetailViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.SeriesDetailViewModel
import io.github.hanryu27.openiptv.core.model.Episode
import io.github.hanryu27.openiptv.core.model.Movie
import io.github.hanryu27.openiptv.core.model.SeriesSummary
import io.github.hanryu27.openiptv.core.ui.components.Poster
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.feature.tv.R

private const val YEAR_CHARS = 4
private val POSTER_WIDTH = 180.dp

/** Ficha de una película con el mando (REQ-XT-02): el botón «Ver» ya tiene el foco. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvMovieDetailScreen(
    sourceId: Long,
    item: CatalogItem,
    onPlay: () -> Unit,
    viewModel: MovieDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playFocus = remember { FocusRequester() }
    LaunchedEffect(sourceId, item.id) {
        viewModel.start(sourceId, Movie(item.id, item.title, item.imageUrl, null, null, item.extension))
        runCatching { playFocus.requestFocus() }
    }
    val detail = state.detail
    Row(
        Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Poster(detail?.movie?.posterUrl ?: item.imageUrl, item.title, Modifier.width(POSTER_WIDTH))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(detail?.movie?.title ?: item.title, style = MaterialTheme.typography.headlineMedium)
            Text(
                listOfNotNull(
                    detail?.releaseDate?.take(
                        YEAR_CHARS,
                    ),
                    detail?.duration,
                    detail?.genre,
                    detail?.movie?.rating?.let {
                        "★ $it"
                    },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(
                onClick = {
                    viewModel.play()
                    onPlay()
                },
                modifier = Modifier.focusRequester(playFocus),
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Text(stringResource(R.string.tv_detail_play))
            }
            state.error?.let { Text(it.message(), color = MaterialTheme.colorScheme.error) }
            detail?.plot?.let {
                Text(it, maxLines = 6, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            }
            detail?.cast?.let {
                Text(
                    stringResource(R.string.tv_detail_cast, it),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            detail?.director?.let {
                Text(stringResource(R.string.tv_detail_director, it), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Ficha de una serie con el mando (REQ-XT-03): temporadas arriba y, debajo, los episodios; OK reproduce. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvSeriesDetailScreen(
    sourceId: Long,
    item: CatalogItem,
    onPlay: () -> Unit,
    viewModel: SeriesDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(sourceId, item.id) {
        viewModel.start(
            sourceId,
            SeriesSummary(item.id, item.title, item.imageUrl, null, null, null, item.subtitle, null),
        )
    }
    val detail = state.detail
    val series = detail?.series
    Row(
        Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
    ) {
        Column(Modifier.width(POSTER_WIDTH), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Poster(series?.coverUrl ?: item.imageUrl, item.title, Modifier.width(POSTER_WIDTH))
            Text(series?.title ?: item.title, style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(
                    series?.releaseDate?.take(YEAR_CHARS),
                    series?.genre,
                    series?.rating?.let {
                        "★ $it"
                    },
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.error?.let { Text(it.message(), color = MaterialTheme.colorScheme.error) }
            series?.plot?.let {
                Text(it, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            }
            if (detail != null && detail.seasons.isNotEmpty()) {
                val seasonFocus = remember { FocusRequester() }
                LaunchedEffect(detail.seasons) { runCatching { seasonFocus.requestFocus() } }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(detail.seasons) { season ->
                        FilterChip(
                            selected = state.season == season,
                            onClick = { viewModel.selectSeason(season) },
                            modifier =
                                if (season ==
                                    detail.seasons.first()
                                ) {
                                    Modifier.focusRequester(seasonFocus)
                                } else {
                                    Modifier
                                },
                        ) { Text(stringResource(R.string.tv_detail_season, season)) }
                    }
                }
                val episodes = state.season?.let(detail::episodesOf).orEmpty()
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(episodes, key = { it.id }) { episode ->
                        EpisodeRow(episode) {
                            viewModel.play(episode)
                            onPlay()
                        }
                    }
                }
            } else if (state.loading) {
                Text(stringResource(R.string.tv_catalog_loading))
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EpisodeRow(
    episode: Episode,
    onClick: () -> Unit,
) {
    ListItem(
        selected = false,
        onClick = onClick,
        leadingContent = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
        overlineContent = { Text(stringResource(R.string.tv_detail_episode, episode.number)) },
        headlineContent = {
            Text(
                episode.title.ifBlank {
                    stringResource(R.string.tv_detail_episode, episode.number)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent =
            listOfNotNull(episode.duration, episode.plot).takeIf { it.isNotEmpty() }?.let { lines ->
                { Text(lines.joinToString(" · "), maxLines = 2, overflow = TextOverflow.Ellipsis) }
            },
    )
}
