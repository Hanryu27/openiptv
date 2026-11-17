package io.github.hanryu27.openiptv.feature.mobile

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.hanryu27.openiptv.core.model.Features
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.presentation.CatalogItem
import io.github.hanryu27.openiptv.core.ui.navigation.popKeepingRoot
import io.github.hanryu27.openiptv.feature.mobile.about.AboutScreen
import io.github.hanryu27.openiptv.feature.mobile.catalog.CatalogTab
import io.github.hanryu27.openiptv.feature.mobile.catalog.MovieDetailScreen
import io.github.hanryu27.openiptv.feature.mobile.catalog.SeriesDetailScreen
import io.github.hanryu27.openiptv.feature.mobile.channels.ChannelsTab
import io.github.hanryu27.openiptv.feature.mobile.favorites.FavoritesTab
import io.github.hanryu27.openiptv.feature.mobile.guide.GuideTab
import io.github.hanryu27.openiptv.feature.mobile.player.PlayerScreen
import io.github.hanryu27.openiptv.feature.mobile.recents.RecentsTab
import io.github.hanryu27.openiptv.feature.mobile.sources.SourceEditorScreen
import io.github.hanryu27.openiptv.feature.mobile.sources.SourcesTab
import kotlinx.serialization.Serializable

@Serializable
private data object Home : NavKey

@Serializable
private data object Player : NavKey

@Serializable
private data object About : NavKey

/** [sourceId] `null` = fuente nueva. Si el fichero ya se eligió en la lista, vienen [fileUri] y [fileLabel]. */
@Serializable
private data class SourceEditor(
    val sourceId: Long?,
    val type: SourceType,
    val fileUri: String? = null,
    val fileLabel: String? = null,
) : NavKey

/** Ficha de una película o de una serie de un catálogo Xtream (F4b); lleva lo que la lista ya sabía. */
@Serializable
private data class MovieDetail(
    val sourceId: Long,
    val id: Long,
    val title: String,
    val imageUrl: String?,
    val extension: String?,
) : NavKey

@Serializable
private data class SeriesDetail(
    val sourceId: Long,
    val id: Long,
    val title: String,
    val imageUrl: String?,
    val genre: String?,
) : NavKey

private enum class HomeTab(
    val icon: ImageVector,
    val label: Int,
) {
    CHANNELS(Icons.Filled.Tv, R.string.tab_channels),
    GUIDE(Icons.Filled.CalendarMonth, R.string.tab_guide),
    CINEMA(Icons.Filled.Movie, R.string.tab_cinema),
    FAVORITES(Icons.Filled.Star, R.string.tab_favorites),
    RECENTS(Icons.Filled.History, R.string.tab_recents),
    SOURCES(Icons.Filled.Storage, R.string.tab_sources),
}

/** Raíz de la UI móvil: pestañas, editor de fuentes y reproductor a pantalla completa. */
@Composable
fun MobileApp() {
    val backStack = rememberNavBackStack(Home)
    NavDisplay(
        backStack = backStack,
        onBack = { backStack.popKeepingRoot() },
        entryDecorators =
            listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
        entryProvider =
            entryProvider {
                entry<Home> {
                    HomeScreen(
                        onOpenPlayer = { backStack.add(Player) },
                        onOpenMovie = { sourceId, item ->
                            backStack.add(MovieDetail(sourceId, item.id, item.title, item.imageUrl, item.extension))
                        },
                        onOpenSeries = { sourceId, item ->
                            backStack.add(SeriesDetail(sourceId, item.id, item.title, item.imageUrl, item.subtitle))
                        },
                        onAddUrl = { backStack.add(SourceEditor(null, SourceType.M3U_URL)) },
                        onAddXtream = { backStack.add(SourceEditor(null, SourceType.XTREAM)) },
                        onAddFile = {
                            uri,
                            label,
                            ->
                            backStack.add(SourceEditor(null, SourceType.M3U_FILE, uri, label))
                        },
                        onEditSource = { id -> backStack.add(SourceEditor(id, SourceType.M3U_URL)) },
                        onOpenAbout = { backStack.add(About) },
                    )
                }
                entry<SourceEditor> { key ->
                    SourceEditorScreen(
                        sourceId = key.sourceId,
                        type = key.type,
                        initialFileUri = key.fileUri,
                        initialFileLabel = key.fileLabel,
                        onClose = { backStack.popKeepingRoot() },
                    )
                }
                entry<MovieDetail> { key ->
                    MovieDetailScreen(
                        sourceId = key.sourceId,
                        item = CatalogItem(key.id, key.title, key.imageUrl, null, key.extension),
                        onPlay = { backStack.add(Player) },
                        onClose = { backStack.popKeepingRoot() },
                    )
                }
                entry<SeriesDetail> { key ->
                    SeriesDetailScreen(
                        sourceId = key.sourceId,
                        item = CatalogItem(key.id, key.title, key.imageUrl, key.genre),
                        onPlay = { backStack.add(Player) },
                        onClose = { backStack.popKeepingRoot() },
                    )
                }
                entry<About> {
                    AboutScreen(onClose = { backStack.popKeepingRoot() })
                }
                entry<Player> {
                    PlayerScreen(onClose = { backStack.popKeepingRoot() })
                }
            },
    )
}

@Composable
private fun HomeScreen(
    onOpenPlayer: () -> Unit,
    onOpenMovie: (Long, CatalogItem) -> Unit,
    onOpenSeries: (Long, CatalogItem) -> Unit,
    onAddUrl: () -> Unit,
    onAddXtream: () -> Unit,
    onAddFile: (String, String) -> Unit,
    onEditSource: (Long) -> Unit,
    onOpenAbout: () -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(HomeTab.CHANNELS) }
    // Cada pestaña tiene su propio Scaffold con TopAppBar, que ya deja sitio a la barra de estado. Aquí solo se reserva
    // el sitio de la barra inferior y se marcan sus márgenes como consumidos, para no sumarlos dos veces.
    Scaffold(
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            NavigationBar {
                HomeTab.entries.filter { Features.EPG || it != HomeTab.GUIDE }.forEach { entry ->
                    NavigationBarItem(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        icon = { Icon(entry.icon, contentDescription = null) },
                        label = { Text(stringResource(entry.label)) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding)) {
            when (tab) {
                HomeTab.CHANNELS -> ChannelsTab(onOpenPlayer = onOpenPlayer, onAddSource = { tab = HomeTab.SOURCES })
                HomeTab.GUIDE -> GuideTab(onOpenPlayer = onOpenPlayer)
                HomeTab.CINEMA ->
                    CatalogTab(
                        onOpenMovie = onOpenMovie,
                        onOpenSeries = onOpenSeries,
                        onOpenPlayer = onOpenPlayer,
                    )
                HomeTab.FAVORITES -> FavoritesTab(onOpenPlayer = onOpenPlayer)
                HomeTab.RECENTS -> RecentsTab(onOpenPlayer = onOpenPlayer)
                HomeTab.SOURCES ->
                    SourcesTab(
                        onAddUrl = onAddUrl,
                        onAddXtream = onAddXtream,
                        onAddFile = onAddFile,
                        onEdit = onEditSource,
                        onOpenAbout = onOpenAbout,
                    )
            }
        }
    }
}
