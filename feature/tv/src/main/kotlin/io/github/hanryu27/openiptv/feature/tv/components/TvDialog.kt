package io.github.hanryu27.openiptv.feature.tv.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text

/**
 * Diálogo para mando: título, texto opcional y botones en columna. `tv-material` no trae diálogos, y el de Material 3
 * no maneja bien el foco con el D-pad.
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvDialog(
    title: String,
    actions: List<DialogAction>,
    onDismiss: () -> Unit,
    message: String? = null,
) {
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            colors =
                androidx.tv.material3.SurfaceDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
        ) {
            Column(
                modifier = Modifier.width(520.dp).padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                if (message != null) Text(message, style = MaterialTheme.typography.bodyLarge)
                actions.forEachIndexed { index, action ->
                    Button(
                        onClick = action.onClick,
                        modifier = Modifier.width(456.dp).let { if (index == 0) it.focusRequester(firstFocus) else it },
                    ) { Text(action.label) }
                }
            }
        }
    }
}
