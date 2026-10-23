package io.github.hanryu27.openiptv.feature.mobile.sources

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.domain.viewmodel.SourcesViewModel
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.XtreamAccount
import io.github.hanryu27.openiptv.core.ui.components.EmptyState
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.feature.mobile.R

/** Pestaña "Fuentes": listas del usuario con su estado, y alta, edición, refresco y borrado. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourcesTab(
    onAddUrl: () -> Unit,
    onAddXtream: () -> Unit,
    onAddFile: (uri: String, label: String) -> Unit,
    onEdit: (sourceId: Long) -> Unit,
    viewModel: SourcesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var choosingKind by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Source?>(null) }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) onAddFile(uri.toString(), displayName(context, uri))
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sources_title)) },
                actions = {
                    if (state.sources.isNotEmpty()) {
                        IconButton(onClick = viewModel::refreshAll) {
                            Icon(Icons.Filled.Refresh, stringResource(R.string.sources_refresh_all))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { choosingKind = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.sources_add)) },
            )
        },
    ) { padding ->
        if (state.loaded && state.sources.isEmpty()) {
            EmptyState(
                icon = Icons.Filled.Storage,
                title = stringResource(R.string.sources_empty),
                message = stringResource(R.string.sources_empty_message),
                modifier = Modifier.padding(padding),
            )
        } else {
            LazyColumn(Modifier.padding(padding).fillMaxSize()) {
                items(state.sources, key = { it.id }) { source ->
                    SourceRow(
                        source = source,
                        refreshing = source.id in state.refreshing,
                        guideBusy = source.id in state.guideBusy,
                        onRefresh = { viewModel.refresh(source.id) },
                        onRefreshGuide = { viewModel.refreshGuide(source.id) },
                        onEdit = { onEdit(source.id) },
                        onDelete = { deleting = source },
                    )
                }
            }
        }
    }

    if (choosingKind) {
        AlertDialog(
            onDismissRequest = { choosingKind = false },
            title = { Text(stringResource(R.string.sources_add)) },
            text = {
                Column {
                    ListItem(
                        modifier =
                            Modifier.clickableItem {
                                choosingKind = false
                                onAddUrl()
                            },
                        leadingContent = { Icon(Icons.Filled.Link, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.sources_add_url)) },
                    )
                    ListItem(
                        modifier =
                            Modifier.clickableItem {
                                choosingKind = false
                                onAddXtream()
                            },
                        leadingContent = { Icon(Icons.Filled.Dns, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.sources_add_xtream)) },
                    )
                    ListItem(
                        modifier =
                            Modifier.clickableItem {
                                choosingKind = false
                                picker.launch(arrayOf("*/*"))
                            },
                        leadingContent = { Icon(Icons.Filled.Description, contentDescription = null) },
                        headlineContent = { Text(stringResource(R.string.sources_add_file)) },
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { choosingKind = false },
                ) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    deleting?.let { source ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.sources_delete_title, source.name)) },
            text = { Text(stringResource(R.string.sources_delete_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(source.id)
                    deleting = null
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun SourceRow(
    source: Source,
    refreshing: Boolean,
    guideBusy: Boolean,
    onRefresh: () -> Unit,
    onRefreshGuide: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    ListItem(
        leadingContent = {
            Icon(
                imageVector =
                    when (source.type) {
                        SourceType.M3U_URL -> Icons.Filled.Link
                        SourceType.M3U_FILE -> Icons.Filled.Description
                        SourceType.XTREAM -> Icons.Filled.Dns
                    },
                contentDescription =
                    stringResource(
                        when (source.type) {
                            SourceType.M3U_URL -> R.string.sources_type_url
                            SourceType.M3U_FILE -> R.string.sources_type_file
                            SourceType.XTREAM -> R.string.sources_type_xtream
                        },
                    ),
            )
        },
        headlineContent = { Text(source.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = locationSummary(source),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodySmall,
                )
                val error = source.lastError
                when {
                    refreshing ->
                        Text(
                            stringResource(R.string.sources_refreshing),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    error != null ->
                        Text(
                            text = stringResource(R.string.sources_failed_prefix, error.message()),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    source.lastRefreshAt == null ->
                        Text(
                            stringResource(R.string.sources_never_refreshed),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    else ->
                        Text(
                            stringResource(R.string.sources_updated, relativeTime(source.lastRefreshAt!!)),
                            style = MaterialTheme.typography.bodySmall,
                        )
                }
                source.account?.let { account ->
                    Text(accountSummary(account), style = MaterialTheme.typography.bodySmall)
                }
                if (source.hasEpg) GuideStatus(source, guideBusy)
            }
        },
        trailingContent = {
            Box {
                if (refreshing) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Filled.MoreVert, stringResource(R.string.sources_more))
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.sources_refresh)) },
                        onClick = {
                            menu = false
                            onRefresh()
                        },
                    )
                    if (source.hasEpg) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sources_refresh_guide)) },
                            onClick = {
                                menu = false
                                onRefreshGuide()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.sources_edit)) },
                        onClick = {
                            menu = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.delete)) },
                        onClick = {
                            menu = false
                            onDelete()
                        },
                    )
                }
            }
        },
    )
}

/** Estado de la guía de la fuente: importando, con error o la fecha de la última importación. */
@Composable
private fun GuideStatus(
    source: Source,
    busy: Boolean,
) {
    val error = source.epgError
    val refreshedAt = source.epgRefreshedAt
    when {
        busy -> Text(stringResource(R.string.sources_guide_importing), style = MaterialTheme.typography.bodySmall)
        error != null ->
            Text(
                stringResource(R.string.sources_guide_failed, error.message()),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        refreshedAt != null ->
            Text(
                stringResource(R.string.sources_guide_updated, relativeTime(refreshedAt)),
                style = MaterialTheme.typography.bodySmall,
            )
        else -> Text(stringResource(R.string.sources_guide_pending), style = MaterialTheme.typography.bodySmall)
    }
}

/** «Cuenta activa · caduca el 3 mar 2027 · 2 conexiones». */
@Composable
private fun accountSummary(account: XtreamAccount): String {
    val status =
        if (account.isActive) {
            stringResource(R.string.sources_account_active)
        } else {
            stringResource(R.string.sources_account_inactive, account.status.orEmpty())
        }
    val expiry =
        account.expiresAt?.let {
            stringResource(
                R.string.sources_account_expires,
                DateUtils.formatDateTime(
                    LocalContext.current,
                    it,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR,
                ),
            )
        } ?: stringResource(R.string.sources_account_no_expiry)
    val connections =
        account.maxConnections?.let { pluralStringResource(R.plurals.sources_account_connections, it, it) }
    return listOfNotNull(status, expiry, connections).joinToString(" · ")
}

/** Solo el servidor: la URL completa puede llevar usuario y contraseña. */
private fun locationSummary(source: Source): String =
    when (source.type) {
        SourceType.M3U_URL, SourceType.XTREAM -> source.location.toUri().host ?: ""
        SourceType.M3U_FILE -> source.name
    }

@Composable
private fun relativeTime(millis: Long): String =
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

private fun displayName(
    context: Context,
    uri: Uri,
): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment.orEmpty()

private fun Modifier.clickableItem(onClick: () -> Unit): Modifier =
    this.fillMaxWidth().then(Modifier.clickable(onClick = onClick))
