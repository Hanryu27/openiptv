package io.github.hanryu27.openiptv.feature.tv.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Storage
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.NavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.sources.TvSourcesScreen

private enum class Section(
    val icon: ImageVector,
    val label: Int,
) {
    SOURCES(Icons.Filled.Storage, R.string.tv_nav_sources),
}

/** Pantalla principal: panel lateral plegable (se abre con la flecha izquierda) y la sección elegida. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeScreen(
    onAddUrl: () -> Unit,
    onAddFile: (uri: String, label: String) -> Unit,
    onEditSource: (sourceId: Long) -> Unit,
) {
    var section by rememberSaveable { mutableStateOf(Section.SOURCES) }
    NavigationDrawer(
        drawerContent = {
            Column(
                modifier = Modifier.fillMaxHeight().padding(12.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                horizontalAlignment = Alignment.Start,
            ) {
                Section.entries.forEach { entry ->
                    NavigationDrawerItem(
                        selected = section == entry,
                        onClick = { section = entry },
                        leadingContent = { Icon(entry.icon, contentDescription = null) },
                    ) { Text(stringResource(entry.label)) }
                }
            }
        },
    ) {
        Box(Modifier.fillMaxHeight()) {
            when (section) {
                Section.SOURCES -> TvSourcesScreen(onAddUrl = onAddUrl, onAddFile = onAddFile, onEdit = onEditSource)
            }
        }
    }
}
