package io.github.hanryu27.openiptv.feature.mobile.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.domain.viewmodel.CatalogItem
import io.github.hanryu27.openiptv.core.domain.viewmodel.MovieDetailViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.SeriesDetailViewModel
import io.github.hanryu27.openiptv.core.model.Episode
import io.github.hanryu27.openiptv.core.model.Movie
import io.github.hanryu27.openiptv.core.model.SeriesSummary
import io.github.hanryu27.openiptv.core.ui.components.Poster
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.feature.mobile.R

/** Ficha de una película (REQ-XT-02): póster, datos, sinopsis y el botón para verla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MovieDetailScreen(
    sourceId: Long,
    item: CatalogItem,
    onPlay: () -> Unit,
    onClose: () -> Unit,
    viewModel: MovieDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(sourceId, item.id) {
        viewModel.start(sourceId, Movie(item.id, item.title, item.imageUrl, null, null, item.extension))
    }
    val detail = state.detail
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(detail?.movie?.title ?: item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Poster(detail?.movie?.posterUrl ?: item.imageUrl, item.title, Modifier.width(140.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(detail?.movie?.title ?: item.title, style = MaterialTheme.typography.titleLarge)
                            listOfNotNull(
                                detail?.releaseDate?.take(
                                    YEAR_CHARS,
                                ),
                                detail?.duration,
                                detail?.genre,
                                detail?.movie?.rating?.let {
                                    "★ $it"
                                },
                            ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                            Button(onClick = {
                                viewModel.play()
                                onPlay()
                            }) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Text(stringResource(R.string.detail_play))
                            }
                        }
                    }
                }
                state.error?.let { item { Text(it.message(), color = MaterialTheme.colorScheme.error) } }
                detail?.plot?.let { item { Text(it, style = MaterialTheme.typography.bodyLarge) } }
                detail?.cast?.let { item { Labelled(stringResource(R.string.detail_cast), it) } }
                detail?.director?.let { item { Labelled(stringResource(R.string.detail_director), it) } }
            }
        }
    }
}

/** Ficha de una serie (REQ-XT-03): temporadas y episodios; al elegir uno, se reproduce y los siguientes quedan en cola. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesDetailScreen(
    sourceId: Long,
    item: CatalogItem,
    onPlay: () -> Unit,
    onClose: () -> Unit,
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
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(series?.title ?: item.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Poster(series?.coverUrl ?: item.imageUrl, item.title, Modifier.width(120.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(series?.title ?: item.title, style = MaterialTheme.typography.titleLarge)
                            listOfNotNull(
                                series?.releaseDate?.take(YEAR_CHARS),
                                series?.genre,
                                series?.rating?.let { "★ $it" },
                            ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
                state.error?.let { item { Text(it.message(), color = MaterialTheme.colorScheme.error) } }
                series?.plot?.let { item { Text(it, style = MaterialTheme.typography.bodyLarge) } }
                detail?.cast?.let { item { Labelled(stringResource(R.string.detail_cast), it) } }
                if (detail != null && detail.seasons.isNotEmpty()) {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(detail.seasons) { season ->
                                FilterChip(
                                    selected = state.season == season,
                                    onClick = { viewModel.selectSeason(season) },
                                    label = { Text(stringResource(R.string.detail_season, season)) },
                                )
                            }
                        }
                    }
                    val episodes = state.season?.let(detail::episodesOf).orEmpty()
                    items(episodes, key = { it.id }) { episode ->
                        EpisodeRow(episode) {
                            viewModel.play(episode)
                            onPlay()
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(Icons.Filled.PlayArrow, contentDescription = null) },
        overlineContent = { Text(stringResource(R.string.detail_episode, episode.number)) },
        headlineContent = {
            Text(
                episode.title.ifBlank {
                    stringResource(R.string.detail_episode, episode.number)
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent =
            if (episode.plot != null || episode.duration != null) {
                {
                    Column {
                        episode.duration?.let { Text(it, style = MaterialTheme.typography.labelMedium) }
                        episode.plot?.let { Text(it, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    }
                }
            } else {
                null
            },
    )
}

@Composable
private fun Labelled(
    label: String,
    value: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

private const val YEAR_CHARS = 4
