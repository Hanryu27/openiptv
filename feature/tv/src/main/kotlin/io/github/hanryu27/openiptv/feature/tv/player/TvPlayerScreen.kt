package io.github.hanryu27.openiptv.feature.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import io.github.hanryu27.openiptv.core.domain.viewmodel.PlayerViewModel

/** Reproductor de TV (provisional en este commit: vídeo y salida con Atrás). */
@Composable
fun TvPlayerScreen(
    onClose: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val player by viewModel.player.collectAsStateWithLifecycle()
    var leaving by remember { mutableStateOf(false) }
    BackHandler {
        if (!leaving) {
            leaving = true
            viewModel.stop()
            onClose()
        }
    }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        player?.let {
            ContentFrame(
                player = it,
                modifier = Modifier.fillMaxSize(),
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                contentScale = ContentScale.Fit,
            )
        }
    }
}
