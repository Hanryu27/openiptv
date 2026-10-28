package io.github.hanryu27.openiptv.feature.tv.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.domain.viewmodel.CatalogItem
import io.github.hanryu27.openiptv.core.domain.viewmodel.CatalogViewModel
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.ui.components.Poster
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.components.TvTextInputDialog

/**
 * Películas o series de una cuenta Xtream con el mando (REQ-XT-02, REQ-XT-03, REQ-TV-02): categorías a la izquierda
 * y, a la derecha, la rejilla de pósters de la categoría enfocada. OK abre la ficha.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvCatalogScreen(
    kind: CatalogKind,
    onOpenMovie: (sourceId: Long, item: CatalogItem) -> Unit,
    onOpenSeries: (sourceId: Long, item: CatalogItem) -> Unit,
    onOpenPlayer: () -> Unit,
    viewModel: CatalogViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var searching by remember { mutableStateOf(false) }
    // Las dos secciones del panel (películas y series) comparten el modelo: se le dice cuál se muestra.
    LaunchedEffect(kind) { viewModel.setKind(kind) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                stringResource(
                    if (kind ==
                        CatalogKind.MOVIES
                    ) {
                        R.string.tv_catalog_movies
                    } else {
                        R.string.tv_catalog_series
                    },
                ),
                style = MaterialTheme.typography.headlineMedium,
            )
            if (state.accountId != null) {
                Button(onClick = { searching = true }) {
                    Icon(Icons.Filled.Search, contentDescription = null)
                    Text(
                        if (state.query.isEmpty()) {
                            stringResource(R.string.tv_catalog_search)
                        } else {
                            stringResource(R.string.tv_catalog_search_active, state.query)
                        },
                    )
                }
            }
        }
        val accountId = state.accountId
        when {
            accountId == null && !state.loading ->
                Text(stringResource(R.string.tv_catalog_no_account), style = MaterialTheme.typography.bodyLarge)
            accountId == null -> Unit
            else -> {
                if (state.accounts.size > 1) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.accounts, key = { it.id }) { account ->
                            FilterChip(
                                selected = account.id == accountId,
                                onClick = { viewModel.selectAccount(account.id) },
                            ) {
                                Text(account.name)
                            }
                        }
                    }
                }
                val error = state.error
                if (error != null) {
                    Text(
                        stringResource(R.string.tv_catalog_error, error.message()),
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = viewModel::reload) { Text(stringResource(R.string.tv_retry)) }
                }
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    LazyColumn(
                        Modifier.width(CATEGORY_WIDTH).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        item {
                            CategoryRow(
                                stringResource(R.string.tv_catalog_all),
                                state.categoryId == null && state.categories != null,
                            ) {
                                viewModel.selectCategory(null)
                            }
                        }
                        items(state.categories.orEmpty(), key = { it.id }) { category ->
                            CategoryRow(
                                category.name.ifEmpty { stringResource(R.string.tv_catalog_uncategorized) },
                                state.categoryId == category.id,
                            ) {
                                viewModel.selectCategory(category.id)
                            }
                        }
                    }
                    val items = state.items
                    when {
                        state.loading -> Text(stringResource(R.string.tv_catalog_loading))
                        items.isNullOrEmpty() && error == null -> Text(stringResource(R.string.tv_catalog_empty))
                        items != null ->
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(POSTER_WIDTH),
                                contentPadding = PaddingValues(8.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(items, key = { it.id }) { item ->
                                    PosterCard(item) {
                                        when {
                                            kind == CatalogKind.SERIES -> onOpenSeries(accountId, item)
                                            state.isList -> {
                                                viewModel.playListed(item)
                                                onOpenPlayer()
                                            }
                                            else -> onOpenMovie(accountId, item)
                                        }
                                    }
                                }
                            }
                    }
                }
            }
        }
    }
    if (searching) {
        TvTextInputDialog(
            title = stringResource(R.string.tv_catalog_search),
            initial = state.query,
            keyboardType = KeyboardType.Text,
            onConfirm = {
                viewModel.onQuery(it)
                searching = false
            },
            onDismiss = { searching = false },
        )
    }
}

private val CATEGORY_WIDTH = 240.dp
private val POSTER_WIDTH = 150.dp

/** Categoría: al enfocarla se muestran sus títulos sin pulsar OK, como los grupos de canales. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun CategoryRow(
    name: String,
    selected: Boolean,
    onFocus: () -> Unit,
) {
    ListItem(
        selected = selected,
        onClick = onFocus,
        modifier = Modifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocus() },
        headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun PosterCard(
    item: CatalogItem,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors =
            ClickableSurfaceDefaults.colors(
                containerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.primary,
                focusedContentColor = MaterialTheme.colorScheme.onPrimary,
            ),
    ) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Poster(item.imageUrl, item.title, Modifier.fillMaxWidth())
            Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
            (
                item.subtitle ?: item.episodes?.let {
                    pluralStringResource(
                        R.plurals.tv_catalog_episode_count,
                        it,
                        it,
                    )
                }
            )?.let {
                Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
