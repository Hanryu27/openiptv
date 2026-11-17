package io.github.hanryu27.openiptv.feature.tv.sources

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Link
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.model.Features
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.presentation.SourcesViewModel
import io.github.hanryu27.openiptv.core.ui.text.guideStatus
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.core.ui.text.relativeTime
import io.github.hanryu27.openiptv.core.ui.text.summary
import io.github.hanryu27.openiptv.core.ui.text.text
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.components.DialogAction
import io.github.hanryu27.openiptv.feature.tv.components.TvDialog
import io.github.hanryu27.openiptv.core.ui.R as UiR

/** Fuentes en TV: lista de listas del usuario, con alta, edición, refresco y borrado, todo con el mando. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvSourcesScreen(
    onAddUrl: () -> Unit,
    onAddXtream: () -> Unit,
    onAddFile: (uri: String, label: String) -> Unit,
    onEdit: (sourceId: Long) -> Unit,
    viewModel: SourcesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var choosingKind by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<Source?>(null) }
    var deleting by remember { mutableStateOf<Source?>(null) }
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { firstFocus.requestFocus() }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onAddFile(uri.toString(), displayName(context, uri))
        }
    val canPickFiles = remember { canPickFiles(context) }
    val canCreateFiles = remember { canCreateFiles(context) }
    var warnExport by remember { mutableStateOf(false) }
    val exporter =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) viewModel.exportBackup { context.contentResolver.openOutputStream(uri) }
        }
    val importer =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.importBackup { context.contentResolver.openInputStream(uri) }
        }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.tv_sources_title), style = MaterialTheme.typography.headlineMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = { choosingKind = true }, modifier = Modifier.focusRequester(firstFocus)) {
                Text(stringResource(R.string.tv_sources_add))
            }
            if (state.sources.isNotEmpty()) {
                Button(onClick = viewModel::refreshAll) { Text(stringResource(R.string.tv_sources_refresh_all)) }
            }
            // Muchas TV no traen selector de ficheros: sin él no se puede elegir dónde guardar ni de dónde leer.
            if (canCreateFiles && state.sources.isNotEmpty()) {
                Button(onClick = { warnExport = true }) { Text(stringResource(UiR.string.backup_export)) }
            }
            if (canPickFiles) {
                Button(onClick = { importer.launch(arrayOf("application/json", "*/*")) }) {
                    Text(stringResource(UiR.string.backup_import))
                }
            }
        }
        if (state.loaded && state.sources.isEmpty()) {
            Text(stringResource(R.string.tv_sources_empty), style = MaterialTheme.typography.bodyLarge)
        }
        LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(state.sources, key = { it.id }) { source ->
                SourceRow(
                    source,
                    refreshing = source.id in state.refreshing,
                    guideBusy = source.id in state.guideBusy,
                    onClick = { actionsFor = source },
                )
            }
        }
    }

    if (warnExport) {
        TvDialog(
            title = stringResource(UiR.string.backup_export_warning_title),
            message = stringResource(UiR.string.backup_export_warning),
            onDismiss = { warnExport = false },
            actions =
                listOf(
                    DialogAction(stringResource(UiR.string.backup_export_continue)) {
                        warnExport = false
                        exporter.launch("openiptv-backup.json")
                    },
                    DialogAction(stringResource(R.string.tv_cancel)) { warnExport = false },
                ),
        )
    }
    if (state.backupBusy) {
        TvDialog(
            title = stringResource(UiR.string.backup_working),
            onDismiss = {},
            actions = emptyList(),
        )
    }
    state.backupMessage?.let { message ->
        TvDialog(
            title = stringResource(R.string.tv_sources_title),
            message = message.text(),
            onDismiss = viewModel::dismissBackupMessage,
            actions = listOf(DialogAction(stringResource(UiR.string.backup_ok)) { viewModel.dismissBackupMessage() }),
        )
    }

    if (choosingKind) {
        TvDialog(
            title = stringResource(R.string.tv_sources_add),
            onDismiss = { choosingKind = false },
            actions =
                buildList {
                    add(
                        DialogAction(stringResource(R.string.tv_sources_add_url)) {
                            choosingKind = false
                            onAddUrl()
                        },
                    )
                    add(
                        DialogAction(stringResource(R.string.tv_sources_add_xtream)) {
                            choosingKind = false
                            onAddXtream()
                        },
                    )
                    if (canPickFiles) {
                        add(
                            DialogAction(stringResource(R.string.tv_sources_add_file)) {
                                choosingKind = false
                                picker.launch(arrayOf("*/*"))
                            },
                        )
                    }
                    add(DialogAction(stringResource(R.string.tv_cancel)) { choosingKind = false })
                },
        )
    }
    actionsFor?.let { source ->
        TvDialog(
            title = source.name,
            onDismiss = { actionsFor = null },
            actions =
                buildList {
                    add(
                        DialogAction(stringResource(R.string.tv_sources_refresh)) {
                            actionsFor = null
                            viewModel.refresh(source.id)
                        },
                    )
                    if (Features.EPG && source.hasEpg) {
                        add(
                            DialogAction(stringResource(R.string.tv_sources_refresh_guide)) {
                                actionsFor = null
                                viewModel.refreshGuide(source.id)
                            },
                        )
                    }
                    add(
                        DialogAction(stringResource(R.string.tv_sources_edit)) {
                            actionsFor = null
                            onEdit(source.id)
                        },
                    )
                    add(
                        DialogAction(stringResource(R.string.tv_delete)) {
                            actionsFor = null
                            deleting = source
                        },
                    )
                    add(DialogAction(stringResource(R.string.tv_cancel)) { actionsFor = null })
                },
        )
    }
    deleting?.let { source ->
        TvDialog(
            title = stringResource(R.string.tv_sources_delete_title, source.name),
            message = stringResource(R.string.tv_sources_delete_message),
            onDismiss = { deleting = null },
            actions =
                listOf(
                    DialogAction(stringResource(R.string.tv_cancel)) { deleting = null },
                    DialogAction(stringResource(R.string.tv_delete)) {
                        viewModel.delete(source.id)
                        deleting = null
                    },
                ),
        )
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun SourceRow(
    source: Source,
    refreshing: Boolean,
    guideBusy: Boolean,
    onClick: () -> Unit,
) {
    ListItem(
        selected = false,
        onClick = onClick,
        leadingContent = {
            Icon(
                imageVector =
                    when (source.type) {
                        SourceType.M3U_URL -> Icons.Filled.Link
                        SourceType.M3U_FILE -> Icons.Filled.Description
                        SourceType.XTREAM -> Icons.Filled.Dns
                    },
                contentDescription = null,
            )
        },
        headlineContent = { Text(source.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                Text(locationSummary(source), maxLines = 1, overflow = TextOverflow.Ellipsis)
                val error = source.lastError
                val updated = source.lastRefreshAt
                when {
                    refreshing -> Text(stringResource(R.string.tv_sources_refreshing))
                    error != null ->
                        Text(
                            stringResource(R.string.tv_sources_failed_prefix, error.message()),
                            color = MaterialTheme.colorScheme.error,
                        )
                    updated == null -> Text(stringResource(R.string.tv_sources_never_refreshed))
                    else -> Text(stringResource(R.string.tv_sources_updated, relativeTime(updated)))
                }
                source.account?.let { Text(it.summary()) }
                if (Features.EPG && source.hasEpg) {
                    Text(
                        source.guideStatus(guideBusy),
                        color =
                            if (source.epgError != null &&
                                !guideBusy
                            ) {
                                MaterialTheme.colorScheme.error
                            } else {
                                Color.Unspecified
                            },
                    )
                }
            }
        },
    )
}

/** Solo el servidor: la URL completa puede llevar usuario y contraseña. */
private fun locationSummary(source: Source): String =
    when (source.type) {
        SourceType.M3U_URL, SourceType.XTREAM ->
            source.location
                .toUri()
                .host
                .orEmpty()
        SourceType.M3U_FILE -> source.name
    }

internal fun canCreateFiles(context: Context): Boolean {
    val intent = ActivityResultContracts.CreateDocument("application/json").createIntent(context, "x.json")
    return intent.resolveActivity(context.packageManager) != null
}

/** Muchos dispositivos de TV no traen selector de ficheros; sin él, la opción de fichero no se ofrece. */
internal fun canPickFiles(context: Context): Boolean {
    val intent = ActivityResultContracts.OpenDocument().createIntent(context, arrayOf("*/*"))
    return intent.resolveActivity(context.packageManager) != null
}

private fun displayName(
    context: Context,
    uri: Uri,
): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()
