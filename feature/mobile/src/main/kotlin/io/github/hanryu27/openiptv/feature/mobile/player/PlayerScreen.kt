package io.github.hanryu27.openiptv.feature.mobile.player

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import io.github.hanryu27.openiptv.core.domain.viewmodel.PlayerUiState
import io.github.hanryu27.openiptv.core.domain.viewmodel.PlayerViewModel
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.TrackOption
import io.github.hanryu27.openiptv.core.ui.components.ChannelLogo
import io.github.hanryu27.openiptv.core.ui.components.formatDuration
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.feature.mobile.R
import kotlinx.coroutines.delay
import io.github.hanryu27.openiptv.core.ui.R as UiR

private const val CONTROLS_TIMEOUT_MS = 4_000L

/**
 * Reproductor a pantalla completa (REQ-PLAY-02): vídeo, controles que se ocultan solos, anterior/siguiente
 * (zapping dentro del grupo), pistas de audio y subtítulos, solo audio, favorito y PiP. Habla con el servicio
 * únicamente a través del `PlayerViewModel`, es decir, del `MediaController`.
 */
@Composable
fun PlayerScreen(
    onClose: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val inPip = LocalInPictureInPicture.current
    val pip = LocalPictureInPictureHost.current
    val playback = state.playback

    var controlsVisible by remember { mutableStateOf(true) }
    var interaction by remember { mutableLongStateOf(0L) }

    // Al salir se vacía la cola; sin esta marca, ese cambio de estado cerraría la pantalla una segunda vez.
    var leaving by remember { mutableStateOf(false) }

    fun leave() {
        if (leaving) return
        leaving = true
        viewModel.stop()
        onClose()
    }

    BackHandler { leave() }

    // Si no queda nada en cola (p. ej. al restaurar la app tras cerrarse el proceso), no hay qué mostrar.
    LaunchedEffect(playback.connected, playback.channelId, playback.isVod) {
        if (!leaving && playback.connected && playback.channelId == null && !playback.isVod) {
            delay(NO_CHANNEL_GRACE_MS)
            if (!leaving) onClose()
        }
    }

    val wantsPip = playback.isPlaying && !playback.audioOnly
    DisposableEffect(wantsPip) {
        pip?.setEligible(wantsPip)
        onDispose { pip?.setEligible(false) }
    }

    ImmersiveMode(enabled = !inPip)
    KeepScreenOn(playback.isPlaying || playback.isBuffering)
    NotificationPermission()

    LaunchedEffect(controlsVisible, playback.isPlaying, interaction, state.playback.failure) {
        if (controlsVisible && playback.isPlaying && playback.failure == null) {
            delay(CONTROLS_TIMEOUT_MS)
            controlsVisible = false
        }
    }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                    controlsVisible = !controlsVisible
                    interaction++
                },
    ) {
        val currentPlayer = player
        if (currentPlayer != null && !playback.audioOnly) {
            ContentFrame(
                player = currentPlayer,
                modifier =
                    Modifier.fillMaxSize().onGloballyPositioned { coordinates ->
                        val bounds = coordinates.boundsInWindow()
                        pip?.setVideoBounds(
                            android.graphics.Rect(
                                bounds.left.toInt(),
                                bounds.top.toInt(),
                                bounds.right.toInt(),
                                bounds.bottom.toInt(),
                            ),
                        )
                    },
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                contentScale = ContentScale.Fit,
            )
        } else if (playback.audioOnly) {
            AudioOnlyBackdrop(state.channel)
        }

        if (playback.isBuffering && playback.failure == null && playback.reconnectAttempt == 0) {
            CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        }

        StatusOverlay(
            state,
            onRetry = viewModel::retry,
            onLeave = ::leave,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 120.dp),
        )

        if (!inPip) {
            AnimatedVisibility(
                visible = controlsVisible || playback.failure != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize(),
            ) {
                Controls(
                    state = state,
                    onBack = ::leave,
                    onTogglePlay = {
                        viewModel.togglePlayPause()
                        interaction++
                    },
                    onPrevious = {
                        viewModel.previous()
                        interaction++
                    },
                    onNext = {
                        viewModel.next()
                        interaction++
                    },
                    onSeekBy = {
                        viewModel.seekBy(it)
                        interaction++
                    },
                    onSeekTo = {
                        viewModel.seekTo(it)
                        interaction++
                    },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onToggleAudioOnly = viewModel::toggleAudioOnly,
                    onSelectAudio = viewModel::selectAudioTrack,
                    onSelectText = viewModel::selectTextTrack,
                    onPip = { pip?.enter() },
                    canPip = pip != null && !playback.audioOnly,
                )
            }
        }
    }

    if (state.showDataWarning) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDataWarning,
            title = { Text(stringResource(R.string.player_data_warning_title)) },
            text = { Text(stringResource(R.string.player_data_warning_message)) },
            confirmButton = {
                TextButton(
                    onClick = viewModel::confirmDataWarning,
                ) { Text(stringResource(R.string.player_data_warning_confirm)) }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::dismissDataWarning,
                ) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

private const val NO_CHANNEL_GRACE_MS = 500L

@Composable
private fun AudioOnlyBackdrop(channel: Channel?) {
    Column(
        // Arriba del todo: el centro queda libre para los botones de reproducción.
        modifier = Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Top),
    ) {
        if (channel != null) ChannelLogo(channel.logoUrl, channel.name, size = 80.dp)
        Icon(
            Icons.Filled.Headphones,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.7f),
            modifier = Modifier.size(32.dp),
        )
        Text(
            text = stringResource(R.string.player_audio_only_note),
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
    }
}

/** Reconexión en curso o error de reproducción, con su acción. */
@Composable
private fun StatusOverlay(
    state: PlayerUiState,
    onRetry: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier,
) {
    val playback = state.playback
    val failure = playback.failure
    when {
        failure != null ->
            Column(
                modifier = modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    failure.message(),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                    TextButton(onClick = onLeave) { Text(stringResource(R.string.back), color = Color.White) }
                }
            }
        playback.reconnectAttempt > 0 ->
            Column(
                modifier = modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CircularProgressIndicator(color = Color.White)
                Text(stringResource(R.string.player_reconnecting, playback.reconnectAttempt), color = Color.White)
            }
    }
}

@Composable
private fun Controls(
    state: PlayerUiState,
    onBack: () -> Unit,
    onTogglePlay: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleAudioOnly: () -> Unit,
    onSelectAudio: (String) -> Unit,
    onSelectText: (String?) -> Unit,
    onPip: () -> Unit,
    canPip: Boolean,
) {
    val playback = state.playback
    val scrim = Color.Black.copy(alpha = 0.45f)
    Box(Modifier.fillMaxSize()) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(
                        scrim,
                    ).padding(horizontal = 4.dp, vertical = 4.dp)
                    .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.player_back), tint = Color.White)
            }
            Column(Modifier.weight(1f)) {
                if (playback.isVod) {
                    Text(
                        playback.title.orEmpty(),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                state.channel?.let { channel ->
                    channel.number?.let {
                        Text(
                            it.toString(),
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Text(
                        channel.name,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    state.nowNext?.now?.let { programme ->
                        Text(
                            programme.title,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            IconButton(onClick = onToggleFavorite, enabled = state.channel != null) {
                Icon(
                    imageVector = if (state.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription =
                        stringResource(
                            if (state.isFavorite) UiR.string.favorite_remove else UiR.string.favorite_add,
                        ),
                    tint = Color.White,
                )
            }
            TracksMenu(playback.audioTracks, playback.textTracks, playback.textEnabled, onSelectAudio, onSelectText)
            if (canPip) {
                IconButton(onClick = onPip) {
                    Icon(Icons.Filled.PictureInPictureAlt, stringResource(R.string.player_pip), tint = Color.White)
                }
            }
        }

        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val buttonColors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = scrim,
                    contentColor = Color.White,
                    disabledContentColor = Color.White.copy(alpha = 0.3f),
                )
            IconButton(
                onClick = onPrevious,
                enabled = playback.hasPrevious,
                colors = buttonColors,
                modifier = Modifier.size(52.dp),
            ) {
                Icon(Icons.Filled.SkipPrevious, stringResource(R.string.player_previous))
            }
            if (playback.isVod) {
                IconButton(onClick = { onSeekBy(-SEEK_MS) }, colors = buttonColors, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Filled.Replay10, stringResource(R.string.player_rewind))
                }
            }
            IconButton(onClick = onTogglePlay, colors = buttonColors, modifier = Modifier.size(72.dp)) {
                val playing = playback.playWhenReady && playback.failure == null
                Icon(
                    imageVector = if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.player_pause else R.string.player_play),
                    modifier = Modifier.size(40.dp),
                )
            }
            if (playback.isVod) {
                IconButton(onClick = { onSeekBy(SEEK_MS) }, colors = buttonColors, modifier = Modifier.size(52.dp)) {
                    Icon(Icons.Filled.Forward10, stringResource(R.string.player_forward))
                }
            }
            IconButton(
                onClick = onNext,
                enabled = playback.hasNext,
                colors = buttonColors,
                modifier = Modifier.size(52.dp),
            ) {
                Icon(Icons.Filled.SkipNext, stringResource(R.string.player_next))
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(scrim)
                    .padding(8.dp)
                    .align(Alignment.BottomCenter),
        ) {
            if (playback.isVod && playback.durationMs > 0) {
                SeekBar(playback.positionMs, playback.durationMs, onSeekTo)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                FilledIconToggleButton(checked = playback.audioOnly, onCheckedChange = { onToggleAudioOnly() }) {
                    Icon(
                        imageVector =
                            if (playback.audioOnly) {
                                Icons.AutoMirrored.Filled.VolumeUp
                            } else {
                                Icons.Filled.Headphones
                            },
                        contentDescription =
                            stringResource(
                                if (playback.audioOnly) R.string.player_audio_only_on else R.string.player_audio_only,
                            ),
                    )
                }
            }
        }
    }
}

/** Barra de posición de una película o un episodio: arrastrar salta al soltar. */
@Composable
private fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val fraction = dragging ?: (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            formatDuration(((dragging ?: fraction) * durationMs).toLong()),
            color = Color.White,
            style = MaterialTheme.typography.labelMedium,
        )
        Slider(
            value = fraction,
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onSeekTo((it * durationMs).toLong()) }
                dragging = null
            },
            modifier = Modifier.weight(1f),
        )
        Text(formatDuration(durationMs), color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

private const val SEEK_MS = 10_000L

@Composable
private fun TracksMenu(
    audio: List<TrackOption>,
    text: List<TrackOption>,
    textEnabled: Boolean,
    onSelectAudio: (String) -> Unit,
    onSelectText: (String?) -> Unit,
) {
    // Solo hace falta el menú si hay algo que elegir.
    if (audio.size < 2 && text.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.Subtitles, stringResource(R.string.player_tracks), tint = Color.White)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (audio.size > 1) {
                SectionTitle(stringResource(R.string.player_audio_tracks))
                audio.forEach { track ->
                    TrackItem(track.label, track.selected) {
                        onSelectAudio(track.id)
                        open = false
                    }
                }
            }
            if (text.isNotEmpty()) {
                SectionTitle(stringResource(R.string.player_text_tracks))
                TrackItem(stringResource(R.string.player_text_off), !textEnabled || text.none { it.selected }) {
                    onSelectText(null)
                    open = false
                }
                text.forEach { track ->
                    TrackItem(track.label, textEnabled && track.selected) {
                        onSelectText(track.id)
                        open = false
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun TrackItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        trailingIcon = { if (selected) Icon(Icons.Filled.Check, contentDescription = null) },
    )
}

/** Evita que la pantalla se apague mientras hay vídeo. */
@Composable
private fun KeepScreenOn(keepOn: Boolean) {
    val view = LocalView.current
    DisposableEffect(keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }
}

/** Oculta las barras del sistema mientras se ve vídeo y las restaura al salir. */
@Composable
private fun ImmersiveMode(enabled: Boolean) {
    val activity = LocalActivity.current
    val view = LocalView.current
    DisposableEffect(enabled, activity) {
        val window = activity?.window
        if (window == null || !enabled) return@DisposableEffect onDispose {}
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** Pide el permiso de notificaciones (Android 13+) para que se vean los controles en segundo plano. */
@Composable
private fun NotificationPermission() {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
