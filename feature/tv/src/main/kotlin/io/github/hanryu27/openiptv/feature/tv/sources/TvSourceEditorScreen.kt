package io.github.hanryu27.openiptv.feature.tv.sources

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.domain.usecase.SourceValidation
import io.github.hanryu27.openiptv.core.model.Features
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.XtreamFormat
import io.github.hanryu27.openiptv.core.presentation.SourceEditorViewModel
import io.github.hanryu27.openiptv.core.ui.permission.rememberLocalNetworkPermission
import io.github.hanryu27.openiptv.core.ui.text.label
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.components.TvTextField

/**
 * Alta y edición de una fuente con el mando (REQ-TV-05). Los campos son de texto de Material 3: con el D-pad se
 * navega entre ellos y OK abre el teclado en pantalla. El intervalo se cambia pulsando OK sobre su botón.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvSourceEditorScreen(
    sourceId: Long?,
    type: SourceType,
    initialFileUri: String?,
    initialFileLabel: String?,
    onClose: () -> Unit,
    viewModel: SourceEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val requestLocalNetwork = rememberLocalNetworkPermission()
    val context = LocalContext.current
    val nameFocus = remember { FocusRequester() }
    val saveFocus = remember { FocusRequester() }

    LaunchedEffect(sourceId, type) {
        viewModel.start(sourceId, type)
        if (initialFileUri != null) viewModel.onFileChosen(initialFileUri, initialFileLabel.orEmpty())
        nameFocus.requestFocus()
    }
    LaunchedEffect(state.done) { if (state.done) onClose() }

    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri !=
                null
            ) {
                viewModel.onFileChosen(uri.toString(), uri.lastPathSegment.orEmpty().substringAfterLast('/'))
            }
        }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(
                    horizontal = 96.dp,
                    vertical = 32.dp,
                ).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            stringResource(if (state.sourceId == null) R.string.tv_editor_title_new else R.string.tv_editor_title_edit),
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(stringResource(R.string.tv_editor_keyboard_hint), style = MaterialTheme.typography.bodyMedium)

        val nameError = state.errors[SourceValidation.Field.NAME]
        val locationError = state.errors[SourceValidation.Field.LOCATION]
        TvTextField(
            label = stringResource(R.string.tv_editor_name),
            value = state.name,
            onValueChange = viewModel::onName,
            modifier = Modifier.focusRequester(nameFocus),
            error = nameError?.message(),
        )
        if (state.type != SourceType.M3U_FILE) {
            TvTextField(
                label =
                    stringResource(
                        if (state.type == SourceType.XTREAM) R.string.tv_editor_server else R.string.tv_editor_url,
                    ),
                value = state.location,
                onValueChange = viewModel::onLocation,
                keyboardType = KeyboardType.Uri,
                error = locationError?.message(),
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    state.fileLabel.ifEmpty { stringResource(R.string.tv_editor_no_file) },
                    modifier = Modifier.width(480.dp),
                )
                if (canPickFiles(context)) {
                    Button(onClick = { picker.launch(arrayOf("*/*")) }) {
                        Text(
                            stringResource(
                                if (state.location.isEmpty()) {
                                    R.string.tv_editor_choose_file
                                } else {
                                    R.string.tv_editor_change_file
                                },
                            ),
                        )
                    }
                }
            }
            locationError?.let { Text(it.message(), color = MaterialTheme.colorScheme.error) }
        }
        if (state.type == SourceType.XTREAM) {
            TvTextField(
                label = stringResource(R.string.tv_editor_username),
                value = state.username,
                onValueChange = viewModel::onUsername,
                error = state.errors[SourceValidation.Field.USERNAME]?.message(),
            )
            TvTextField(
                label = stringResource(R.string.tv_editor_password),
                value = state.password,
                onValueChange = viewModel::onPassword,
                keyboardType = KeyboardType.Password,
                secret = true,
                hint = if (state.passwordSaved) stringResource(R.string.tv_editor_password_keep) else null,
                error = state.errors[SourceValidation.Field.PASSWORD]?.message(),
            )
            Button(onClick = { viewModel.onFormat(nextFormat(state.format)) }) {
                Text(stringResource(R.string.tv_editor_format, state.format.label()))
            }
        }
        TvTextField(
            label = stringResource(R.string.tv_editor_user_agent),
            value = state.userAgent,
            onValueChange = viewModel::onUserAgent,
        )
        TvTextField(
            label = stringResource(R.string.tv_editor_referer),
            value = state.referer,
            onValueChange = viewModel::onReferer,
            keyboardType = KeyboardType.Uri,
        )
        if (Features.EPG && state.type != SourceType.XTREAM) {
            TvTextField(
                label = stringResource(R.string.tv_editor_epg_url),
                value = state.epgUrl,
                onValueChange = viewModel::onEpgUrl,
                keyboardType = KeyboardType.Uri,
                hint = stringResource(R.string.tv_editor_epg_hint),
                error = state.errors[SourceValidation.Field.EPG_URL]?.message(),
            )
        }
        Button(
            onClick = { viewModel.onInterval(nextInterval(state.interval)) },
            // Sin esto, el foco bajaría a «Cancelar», que queda más cerca en horizontal.
            modifier = Modifier.focusProperties { down = saveFocus },
        ) {
            Text(stringResource(R.string.tv_editor_interval, state.interval.label()))
        }

        state.importError?.let { error ->
            Text(
                stringResource(R.string.tv_editor_import_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(error.message(), color = MaterialTheme.colorScheme.error)
        }
        if (state.saving) Text(stringResource(R.string.tv_editor_saving))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(onClick = {
                requestLocalNetwork(state.networkUrls, viewModel::save)
            }, enabled = !state.saving, modifier = Modifier.focusRequester(saveFocus)) {
                Text(stringResource(R.string.tv_save))
            }
            Button(onClick = onClose) { Text(stringResource(R.string.tv_cancel)) }
        }
    }
}

private fun nextInterval(current: RefreshInterval): RefreshInterval =
    RefreshInterval.entries[(current.ordinal + 1) % RefreshInterval.entries.size]

private fun nextFormat(current: XtreamFormat): XtreamFormat =
    XtreamFormat.entries[(current.ordinal + 1) % XtreamFormat.entries.size]
