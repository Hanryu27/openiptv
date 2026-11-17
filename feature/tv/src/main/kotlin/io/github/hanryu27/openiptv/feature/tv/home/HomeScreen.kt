package io.github.hanryu27.openiptv.feature.tv.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.model.CatalogKind
import io.github.hanryu27.openiptv.core.model.Features
import io.github.hanryu27.openiptv.core.presentation.CatalogItem
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.about.TvAboutScreen
import io.github.hanryu27.openiptv.feature.tv.catalog.TvCatalogScreen
import io.github.hanryu27.openiptv.feature.tv.channels.TvChannelsScreen
import io.github.hanryu27.openiptv.feature.tv.favorites.TvFavoritesScreen
import io.github.hanryu27.openiptv.feature.tv.guide.TvGuideScreen
import io.github.hanryu27.openiptv.feature.tv.recents.TvRecentsScreen
import io.github.hanryu27.openiptv.feature.tv.sources.TvSourcesScreen
import io.github.hanryu27.openiptv.core.ui.R as UiR

private enum class Section(
    val icon: ImageVector,
    val label: Int,
) {
    CHANNELS(Icons.Filled.Tv, R.string.tv_nav_channels),
    GUIDE(Icons.Filled.CalendarMonth, R.string.tv_nav_guide),
    MOVIES(Icons.Filled.Movie, R.string.tv_nav_movies),
    SERIES(Icons.Filled.VideoLibrary, R.string.tv_nav_series),
    FAVORITES(Icons.Filled.Star, R.string.tv_nav_favorites),
    RECENTS(Icons.Filled.History, R.string.tv_nav_recents),
    SOURCES(Icons.Filled.Storage, R.string.tv_nav_sources),
    ABOUT(Icons.Filled.Info, UiR.string.about_title),
}

/** Pantalla principal: panel lateral plegable (se abre con la flecha izquierda) y la sección elegida. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenPlayer: () -> Unit,
    onOpenMovie: (Long, CatalogItem) -> Unit,
    onOpenSeries: (Long, CatalogItem) -> Unit,
    onAddUrl: () -> Unit,
    onAddXtream: () -> Unit,
    onAddFile: (uri: String, label: String) -> Unit,
    onEditSource: (sourceId: Long) -> Unit,
) {
    var section by rememberSaveable { mutableStateOf(Section.CHANNELS) }
    val focusManager = LocalFocusManager.current
    val selectedItemFocus = remember { FocusRequester() }
    NavigationDrawer(
        drawerContent = {
            Column(
                modifier = Modifier.fillMaxHeight().padding(12.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                Section.entries.filter { Features.EPG || it != Section.GUIDE }.forEach { entry ->
                    NavigationDrawerItem(
                        selected = section == entry,
                        onClick = { section = entry },
                        modifier = if (section == entry) Modifier.focusRequester(selectedItemFocus) else Modifier,
                        leadingContent = { Icon(entry.icon, contentDescription = null) },
                    ) { Text(stringResource(entry.label)) }
                }
            }
        },
    ) {
        Box(
            Modifier.fillMaxHeight().onKeyEvent { event ->
                // Con el foco en el borde izquierdo no hay nada a la izquierda que la búsqueda de foco encuentre
                // (el panel está centrado en vertical): se lleva el foco al elemento elegido del panel.
                if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionLeft) {
                    if (!focusManager.moveFocus(FocusDirection.Left)) runCatching { selectedItemFocus.requestFocus() }
                    true
                } else {
                    false
                }
            },
        ) {
            when (section) {
                Section.CHANNELS -> TvChannelsScreen(onOpenPlayer = onOpenPlayer)
                Section.GUIDE -> TvGuideScreen(onOpenPlayer = onOpenPlayer)
                Section.MOVIES -> TvCatalogScreen(CatalogKind.MOVIES, onOpenMovie, onOpenSeries, onOpenPlayer)
                Section.SERIES -> TvCatalogScreen(CatalogKind.SERIES, onOpenMovie, onOpenSeries, onOpenPlayer)
                Section.FAVORITES -> TvFavoritesScreen(onOpenPlayer = onOpenPlayer)
                Section.RECENTS -> TvRecentsScreen(onOpenPlayer = onOpenPlayer)
                Section.SOURCES ->
                    TvSourcesScreen(
                        onAddUrl = onAddUrl,
                        onAddXtream = onAddXtream,
                        onAddFile = onAddFile,
                        onEdit = onEditSource,
                    )
                Section.ABOUT -> TvAboutScreen()
            }
        }
    }
}
