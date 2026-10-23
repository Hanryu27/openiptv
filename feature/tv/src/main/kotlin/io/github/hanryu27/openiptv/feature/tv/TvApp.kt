package io.github.hanryu27.openiptv.feature.tv

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.ui.navigation.popKeepingRoot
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
                entry<Player> {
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
