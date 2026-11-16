package io.github.hanryu27.openiptv.feature.mobile.about

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.hanryu27.openiptv.core.model.OpenSourceLibrary
import io.github.hanryu27.openiptv.core.presentation.AboutViewModel
import io.github.hanryu27.openiptv.core.ui.text.licenseText
import io.github.hanryu27.openiptv.core.ui.text.reflowParagraphs
import io.github.hanryu27.openiptv.feature.mobile.R
import io.github.hanryu27.openiptv.core.ui.R as UiR

/** Texto largo que se abre en un diálogo: la licencia, los avisos o la licencia de una librería. */
private data class LegalText(
    val title: String,
    val body: String,
)

/** «Acerca de» (D51): versión, código fuente, licencia del proyecto, avisos y librerías de código abierto. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onClose: () -> Unit,
    viewModel: AboutViewModel = hiltViewModel(),
) {
    val about by viewModel.about.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    var open by remember { mutableStateOf<LegalText?>(null) }
    val licenseTitle = stringResource(UiR.string.about_license_name)
    val noticeTitle = stringResource(UiR.string.about_notice)
    val fullTextAt = stringResource(UiR.string.about_full_text_at)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(UiR.string.about_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        val info = about
        if (info == null) {
            LinearProgressIndicator(Modifier.padding(padding).fillMaxWidth())
            return@Scaffold
        }
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(UiR.string.about_app_name), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(UiR.string.about_version, info.versionName))
                    Text(stringResource(UiR.string.about_description), style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(UiR.string.about_source_code)) },
                    supportingContent = { Text(info.sourceCodeUrl) },
                    modifier = Modifier.clickable { uriHandler.openUri(info.sourceCodeUrl) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(UiR.string.about_license)) },
                    supportingContent = { Text(licenseTitle) },
                    modifier = Modifier.clickable { open = LegalText(licenseTitle, info.license) },
                )
            }
            item {
                ListItem(
                    headlineContent = { Text(noticeTitle) },
                    modifier = Modifier.clickable { open = LegalText(noticeTitle, info.notice) },
                )
            }
            item { HorizontalDivider() }
            item {
                Text(
                    stringResource(UiR.string.about_libraries),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(16.dp),
                )
            }
            items(info.libraries, key = { it.id }) { library ->
                LibraryRow(library) { open = LegalText(library.name, library.licenseText(fullTextAt)) }
            }
        }
    }
    open?.let { text ->
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(text.title) },
            text = {
                Text(
                    text.body.reflowParagraphs(),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { open = null }) { Text(stringResource(UiR.string.about_close)) } },
        )
    }
}

@Composable
private fun LibraryRow(
    library: OpenSourceLibrary,
    onClick: () -> Unit,
) {
    ListItem(
        headlineContent = { Text(library.name) },
        supportingContent = {
            Text(listOfNotNull(library.version, library.licenses.joinToString { it.name }).joinToString(" · "))
        },
        modifier = Modifier.clickable(onClick = onClick),
    )
}
