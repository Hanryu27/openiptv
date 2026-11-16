package io.github.hanryu27.openiptv.feature.tv.about

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.presentation.AboutViewModel
import io.github.hanryu27.openiptv.core.ui.text.licenseText
import io.github.hanryu27.openiptv.core.ui.text.reflowParagraphs
import kotlinx.coroutines.launch
import io.github.hanryu27.openiptv.core.ui.R as UiR

/** Cuánto baja o sube el texto con cada pulsación de arriba/abajo, en píxeles. */
private const val SCROLL_STEP_PX = 400f

/**
 * «Acerca de» con el mando (D51): versión, dirección del código, licencia, avisos y librerías. OK abre el texto
 * completo, que se recorre con arriba/abajo; Atrás vuelve a la lista. La TV no suele tener navegador, así que la
 * dirección del código solo se muestra.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvAboutScreen(viewModel: AboutViewModel = hiltViewModel()) {
    val about by viewModel.about.collectAsStateWithLifecycle()
    // Título y texto abiertos. No van al estado guardado: una licencia ocupa decenas de KB.
    var opened by remember { mutableStateOf<Pair<String, String>?>(null) }
    opened?.let { (title, body) ->
        LegalTextPage(title, body) { opened = null }
        return
    }
    val open = { title: String, body: String -> opened = title to body }
    val licenseName = stringResource(UiR.string.about_license_name)
    val noticeTitle = stringResource(UiR.string.about_notice)
    val fullTextAt = stringResource(UiR.string.about_full_text_at)
    Column(
        Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(UiR.string.about_title), style = MaterialTheme.typography.headlineMedium)
        val info = about ?: return@Column
        Text(
            "${stringResource(
                UiR.string.about_app_name,
            )} · ${stringResource(UiR.string.about_version, info.versionName)}",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(stringResource(UiR.string.about_description), style = MaterialTheme.typography.bodyMedium)
        Text(
            "${stringResource(UiR.string.about_source_code)}: ${info.sourceCodeUrl}",
            style = MaterialTheme.typography.bodyMedium,
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item {
                ListItem(
                    selected = false,
                    onClick = { open(licenseName, info.license) },
                    headlineContent = { Text(stringResource(UiR.string.about_license)) },
                    supportingContent = { Text(licenseName) },
                )
            }
            item {
                ListItem(
                    selected = false,
                    onClick = { open(noticeTitle, info.notice) },
                    headlineContent = { Text(noticeTitle) },
                )
            }
            item {
                Text(
                    stringResource(UiR.string.about_libraries),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                )
            }
            items(info.libraries, key = { it.id }) { library ->
                ListItem(
                    selected = false,
                    onClick = { open(library.name, library.licenseText(fullTextAt)) },
                    headlineContent = { Text(library.name) },
                    supportingContent = {
                        Text(
                            listOfNotNull(
                                library.version,
                                library.licenses.joinToString { it.name },
                            ).joinToString(" · "),
                        )
                    },
                )
            }
        }
    }
}

/** Texto largo a pantalla completa: arriba/abajo lo desplazan y Atrás lo cierra. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun LegalTextPage(
    title: String,
    body: String,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp, vertical = 24.dp)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                val step =
                    when (event.key) {
                        Key.DirectionDown -> SCROLL_STEP_PX
                        Key.DirectionUp -> -SCROLL_STEP_PX
                        else -> return@onKeyEvent false
                    }
                if (event.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step) }
                true
            },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.headlineMedium)
        Text(
            body.reflowParagraphs(),
            modifier = Modifier.verticalScroll(scroll),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}
