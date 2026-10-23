package io.github.hanryu27.openiptv.feature.tv

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.darkColorScheme
import io.github.hanryu27.openiptv.core.ui.theme.OpenIptvTheme

/**
 * Tema de la interfaz de TV: oscuro siempre, con el tema de `tv-material` para sus componentes y el de Material 3
 * debajo para los que solo existen allí (campos de texto).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvTheme(content: @Composable () -> Unit) {
    OpenIptvTheme(darkTheme = true) {
        MaterialTheme(colorScheme = darkColorScheme()) {
            Surface(modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(0.dp)) { content() }
        }
    }
}
