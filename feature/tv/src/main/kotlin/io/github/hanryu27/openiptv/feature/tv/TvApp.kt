package io.github.hanryu27.openiptv.feature.tv

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.presentation.CatalogItem
import io.github.hanryu27.openiptv.core.ui.navigation.popKeepingRoot
import io.github.hanryu27.openiptv.feature.tv.catalog.TvMovieDetailScreen
import io.github.hanryu27.openiptv.feature.tv.catalog.TvSeriesDetailScreen
import io.github.hanryu27.openiptv.feature.tv.home.HomeScreen
import io.github.hanryu27.openiptv.feature.tv.player.TvPlayerScreen
import io.github.hanryu27.openiptv.feature.tv.sources.TvSourceEditorScreen
import kotlinx.serialization.Serializable

@Serializable
private data object Home : NavKey

@Serializable
private data object Player : NavKey

/** [sourceId] `null` = fuente nueva. Si el fichero ya se eligió, vienen [fileUri] y [fileLabel]. */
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

/** Raíz de la interfaz de TV: pantalla principal con panel lateral, editor de fuentes y reproductor. */
@Composable
fun TvApp() {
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
                    )
                }
                entry<MovieDetail> { key ->
                    TvMovieDetailScreen(
                        sourceId = key.sourceId,
                        item = CatalogItem(key.id, key.title, key.imageUrl, null, key.extension),
                        onPlay = { backStack.add(Player) },
                    )
                }
                entry<SeriesDetail> { key ->
                    TvSeriesDetailScreen(
                        sourceId = key.sourceId,
                        item = CatalogItem(key.id, key.title, key.imageUrl, key.genre),
                        onPlay = { backStack.add(Player) },
                    )
                }
                // Sin fundido al entrar ni al salir: el vídeo va en un SurfaceView, una capa aparte que no se
                // funde con la pantalla, y durante los 700 ms del fundido el reproductor parpadeaba.
                entry<Player>(metadata = NoTransition) {
                    TvPlayerScreen(onClose = { backStack.popKeepingRoot() })
                }
                entry<SourceEditor> { key ->
                    TvSourceEditorScreen(
                        sourceId = key.sourceId,
                        type = key.type,
                        initialFileUri = key.fileUri,
                        initialFileLabel = key.fileLabel,
                        onClose = { backStack.popKeepingRoot() },
                    )
                }
            },
    )
}

private val NoTransition: Map<String, Any> =
    NavDisplay.transitionSpec { EnterTransition.None togetherWith ExitTransition.None } +
        NavDisplay.popTransitionSpec { EnterTransition.None togetherWith ExitTransition.None }
