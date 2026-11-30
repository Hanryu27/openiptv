package io.github.hanryu27.openiptv.feature.mobile.catalog

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.presentation.CatalogItem
import io.github.hanryu27.openiptv.core.presentation.CatalogViewModel
import io.github.hanryu27.openiptv.core.ui.components.EmptyState
import io.github.hanryu27.openiptv.core.ui.components.Poster
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.feature.mobile.R
import androidx.compose.foundation.lazy.grid.items as gridItems

/**
 * Pestaña «Cine»: películas y series de una cuenta Xtream (REQ-XT-02, REQ-XT-03), con categorías, búsqueda y una
 * rejilla de pósters. El catálogo se pide al servidor al abrir cada categoría.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogTab(
    onOpenMovie: (sourceId: Long, item: CatalogItem) -> Unit,
    onOpenSeries: (sourceId: Long, item: CatalogItem) -> Unit,
    onOpenPlayer: () -> Unit,
    viewModel: CatalogViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var searching by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    if (searching) {
                        OutlinedTextField(
                            value = state.query,
                            onValueChange = viewModel::onQuery,
                            placeholder = { Text(stringResource(R.string.catalog_search)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(stringResource(R.string.catalog_title))
                    }
                },
                actions = {
                    if (state.accountId != null) {
                        IconButton(onClick = {
                            if (searching) viewModel.onQuery("")
                            searching = !searching
                        }) {
                            Icon(
                                if (searching) Icons.Filled.Close else Icons.Filled.Search,
                                stringResource(R.string.catalog_search),
                            )
                        }
                        IconButton(onClick = viewModel::reload) {
                            Icon(Icons.Filled.Refresh, stringResource(R.string.catalog_reload))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val accountId = state.accountId
        if (accountId == null) {
            if (!state.loading) {
                EmptyState(
                    icon = Icons.Filled.Movie,
                    title = stringResource(R.string.catalog_no_account),
                    message = stringResource(R.string.catalog_no_account_message),
                    modifier = Modifier.padding(padding),
                )
            }
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize()) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                CatalogKind.entries.forEachIndexed { index, kind ->
                    SegmentedButton(
                        selected = state.kind == kind,
                        onClick = { viewModel.setKind(kind) },
                        shape = SegmentedButtonDefaults.itemShape(index, CatalogKind.entries.size),
                        // Sin la marca de seleccionado: el relleno ya lo indica y el texto no se desplaza.
                        icon = {},
                    ) {
                        Text(
                            stringResource(
                                if (kind ==
                                    CatalogKind.MOVIES
                                ) {
                                    R.string.catalog_movies
                                } else {
                                    R.string.catalog_series
                                },
                            ),
                        )
                    }
                }
            }
            if (state.accounts.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.accounts, key = { it.id }) { account ->
                        FilterChip(
                            selected = account.id == accountId,
                            onClick = { viewModel.selectAccount(account.id) },
                            label = { Text(account.name) },
                        )
                    }
                }
            }
            state.categories?.takeIf { it.isNotEmpty() }?.let { categories ->
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        FilterChip(
                            selected = state.categoryId == null,
                            onClick = { viewModel.selectCategory(null) },
                            label = { Text(stringResource(R.string.catalog_all)) },
                        )
                    }
                    items(categories.size) { index ->
                        val category = categories[index]
                        FilterChip(
                            selected = state.categoryId == category.id,
                            onClick = { viewModel.selectCategory(category.id) },
                            label = { Text(category.name.ifEmpty { stringResource(R.string.catalog_uncategorized) }) },
                        )
                    }
                }
            }
            if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            val error = state.error
            val items = state.items
            when {
                error != null ->
                    EmptyState(
                        icon = Icons.Filled.Movie,
                        title = stringResource(R.string.catalog_error),
                        message = error.message(),
                        actionLabel = stringResource(R.string.retry),
                        onAction = viewModel::reload,
                    )
                items != null && items.isEmpty() && !state.loading ->
                    EmptyState(icon = Icons.Filled.Movie, title = stringResource(R.string.catalog_empty))
                items != null ->
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(POSTER_WIDTH),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        gridItems(items, key = { it.id }) { item ->
                            PosterCard(
                                item = item,
                                onClick = {
                                    when {
                                        state.kind == CatalogKind.SERIES -> onOpenSeries(accountId, item)
                                        state.isList -> {
                                            viewModel.playListed(item)
                                            onOpenPlayer()
                                        }
                                        else -> onOpenMovie(accountId, item)
                                    }
                                },
                            )
                        }
                    }
            }
        }
    }
}

private val POSTER_WIDTH = 112.dp

@Composable
private fun PosterCard(
    item: CatalogItem,
    onClick: () -> Unit,
) {
    Column(Modifier.clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Poster(item.imageUrl, item.title, Modifier.fillMaxWidth())
        Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
        (item.subtitle ?: item.episodes?.let { pluralStringResource(R.plurals.catalog_episode_count, it, it) })?.let {
            Text(
                it,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
