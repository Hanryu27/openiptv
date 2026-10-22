package io.github.hanryu27.openiptv.feature.mobile.sources

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.domain.usecase.SourceValidation
import io.github.hanryu27.openiptv.core.domain.viewmodel.SourceEditorViewModel
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.feature.mobile.R
import io.github.hanryu27.openiptv.feature.mobile.label
import io.github.hanryu27.openiptv.feature.mobile.message

/**
 * Alta y edición de una fuente (REQ-SRC-01, 02, 04, 05, 06). Al guardar se descarga la lista; si falla, la
 * fuente queda guardada y el error se muestra aquí para poder corregirla.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceEditorScreen(
    sourceId: Long?,
    type: SourceType,
    initialFileUri: String?,
    initialFileLabel: String?,
    onClose: () -> Unit,
    viewModel: SourceEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(sourceId, type) {
        viewModel.start(sourceId, type)
        if (initialFileUri != null) viewModel.onFileChosen(initialFileUri, initialFileLabel.orEmpty())
    }
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
                viewModel.onFileChosen(uri.toString(), uri.lastPathSegment.orEmpty().substringAfterLast('/'))
            }
        }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (state.sourceId ==
                                null
                            ) {
                                R.string.editor_title_new
                            } else {
                                R.string.editor_title_edit
                            },
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                    ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.padding(padding).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val nameError = state.errors[SourceValidation.Field.NAME]
            val locationError = state.errors[SourceValidation.Field.LOCATION]

            OutlinedTextField(
                value = state.name,
                onValueChange = viewModel::onName,
                label = { Text(stringResource(R.string.editor_name)) },
                singleLine = true,
                isError = nameError != null,
                supportingText = nameError?.let { { Text(it.message()) } },
                modifier = Modifier.fillMaxWidth(),
            )

            if (state.type == SourceType.M3U_URL) {
                OutlinedTextField(
                    value = state.location,
                    onValueChange = viewModel::onLocation,
                    label = { Text(stringResource(R.string.editor_url)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    isError = locationError != null,
                    supportingText = locationError?.let { { Text(it.message()) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.editor_file), style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = state.fileLabel.ifEmpty { stringResource(R.string.editor_no_file) },
                            color =
                                if (locationError !=
                                    null
                                ) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                        )
                        locationError?.let {
                            Text(
                                it.message(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    OutlinedButton(onClick = { picker.launch(arrayOf("*/*")) }) {
                        Text(
                            stringResource(
                                if (state.location.isEmpty()) {
                                    R.string.editor_choose_file
                                } else {
                                    R.string.editor_change_file
                                },
                            ),
                        )
                    }
                }
            }

            OutlinedTextField(
                value = state.userAgent,
                onValueChange = viewModel::onUserAgent,
                label = { Text(stringResource(R.string.editor_user_agent)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.referer,
                onValueChange = viewModel::onReferer,
                label = { Text(stringResource(R.string.editor_referer)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
            IntervalPicker(state.interval, viewModel::onInterval)

            state.importError?.let { error ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.editor_import_failed),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(error.message(), color = MaterialTheme.colorScheme.error)
                }
            }

            if (state.saving) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.padding(4.dp))
                    Text(stringResource(R.string.editor_saving))
                }
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }

            Button(onClick = viewModel::save, enabled = !state.saving, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.save))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntervalPicker(
    selected: RefreshInterval,
    onSelect: (RefreshInterval) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selected.label(),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.editor_interval)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            RefreshInterval.entries.forEach { interval ->
                DropdownMenuItem(
                    text = { Text(interval.label()) },
                    onClick = {
                        onSelect(interval)
                        expanded = false
                    },
                )
            }
        }
    }
}
