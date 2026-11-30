package io.github.hanryu27.openiptv.feature.tv.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.ui.compose.ContentFrame
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import androidx.tv.material3.Button
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.ListItem
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.SurfaceDefaults
import androidx.tv.material3.Text
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.EpgProgramme
import io.github.hanryu27.openiptv.core.model.NowNext
import io.github.hanryu27.openiptv.core.model.PlaybackState
import io.github.hanryu27.openiptv.core.presentation.PlayerUiState
import io.github.hanryu27.openiptv.core.presentation.PlayerViewModel
import io.github.hanryu27.openiptv.core.ui.components.ChannelLogo
import io.github.hanryu27.openiptv.core.ui.components.formatClock
import io.github.hanryu27.openiptv.core.ui.components.formatDuration
import io.github.hanryu27.openiptv.core.ui.components.rememberMinuteClock
import io.github.hanryu27.openiptv.core.ui.text.message
import io.github.hanryu27.openiptv.feature.tv.R
import io.github.hanryu27.openiptv.feature.tv.components.DialogAction
import io.github.hanryu27.openiptv.feature.tv.components.TvDialog
import io.github.hanryu27.openiptv.feature.tv.components.TvProgressBar
import kotlinx.coroutines.delay

/** Cuánto se muestra el banner de información al cambiar de canal (REQ-TV-04). */
private const val BANNER_MILLIS = 4_000L
private val BANNER_PROGRAMME_WIDTH = 480.dp

/** Dirección del zapping: arriba = canal siguiente, como la tecla CH+ de un mando de televisión. */
private const val UP_IS_NEXT = true

/**
 * Reproductor de TV. Arriba y abajo cambian de canal dentro de la lista de origen; OK muestra la lista de canales
 * superpuesta; Atrás cierra la lista o sale (REQ-TV-03). Al cambiar de canal sale 4 s un banner con su número,
 * nombre y logo (REQ-TV-04); el programa actual llegará con la EPG (F3).
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun TvPlayerScreen(
    onClose: () -> Unit,
    viewModel: PlayerViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val player by viewModel.player.collectAsStateWithLifecycle()
    val queue by viewModel.queue.collectAsStateWithLifecycle()
    val playback = state.playback
    val rootFocus = remember { FocusRequester() }
    var listOpen by remember { mutableStateOf(false) }
    var tracksOpen by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    // Se incrementa con cada tecla en una película o episodio: muestra la barra de posición unos segundos.
    var vodActivity by remember { mutableLongStateOf(0L) }
    val failed = playback.failure != null

    fun leave() {
        if (leaving) return
        leaving = true
        viewModel.stop()
        onClose()
    }

    BackHandler {
        when {
            tracksOpen -> tracksOpen = false
            listOpen -> listOpen = false
            else -> leave()
        }
    }

    // Sin canal en cola (p. ej. al restaurar tras cerrarse el proceso) no hay nada que mostrar.
    LaunchedEffect(playback.connected, playback.channelId, playback.isVod) {
        val nothingPlaying = playback.connected && playback.channelId == null && !playback.isVod
        if (!leaving && nothingPlaying) {
            delay(NO_CHANNEL_GRACE_MS)
            if (!leaving) onClose()
        }
    }
    // El foco vuelve al reproductor cuando se cierra la lista y no hay un error con botones.
    LaunchedEffect(listOpen, failed) { if (!listOpen && !failed) runCatching { rootFocus.requestFocus() } }
    KeepScreenOn(playback.isPlaying || playback.isBuffering)

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color.Black)
                .focusRequester(rootFocus)
                .focusable()
                .onPreviewKeyEvent { event ->
                    val overlayActive = listOpen || failed || tracksOpen
                    if (overlayActive || event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    if (playback.isVod) {
                        vodActivity++
                        handleVodKey(event.key, viewModel)
                    } else {
                        handleKey(event.key, viewModel, openList = { listOpen = true })
                    }
                },
    ) {
        // Al salir se quita el vídeo antes de la transición: el SurfaceView es una capa aparte que no se desvanece
        // con la pantalla, y su último fotograma se vería un momento encima de la lista.
        player?.takeUnless { leaving }?.let {
            ContentFrame(
                player = it,
                modifier = Modifier.fillMaxSize(),
                surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                contentScale = ContentScale.Fit,
            )
        }

        if (playback.isVod) VodOverlay(playback.title.orEmpty(), playback, vodActivity)

        ChannelBanner(
            state.channel,
            nowNext = state.nowNext,
            position = queue.indexOfFirst { it.id == playback.channelId } + 1,
            total = queue.size,
        )

        if (listOpen) {
            ChannelListOverlay(
                queue = queue,
                currentId = playback.channelId,
                hasTracks = playback.audioTracks.size > 1 || playback.textTracks.isNotEmpty(),
                onPick = { index ->
                    viewModel.playQueueIndex(index)
                    listOpen = false
                },
                onTracks = { tracksOpen = true },
                modifier = Modifier.align(Alignment.CenterEnd),
            )
        }

        StatusPanel(state, onRetry = viewModel::retry, onLeave = ::leave, modifier = Modifier.align(Alignment.Center))
    }

    if (tracksOpen) {
        TracksDialog(state, onAudio = viewModel::selectAudioTrack, onText = viewModel::selectTextTrack, onDismiss = {
            tracksOpen =
                false
        })
    }
}

private const val NO_CHANNEL_GRACE_MS = 500L

/** Cuánto se avanza o retrocede con las flechas en una película o un episodio. */
private const val SEEK_MS = 10_000L

/** Teclas con una película o un episodio: izquierda y derecha saltan, OK pausa, arriba y abajo cambian de episodio. */
private fun handleVodKey(
    key: Key,
    viewModel: PlayerViewModel,
): Boolean =
    when (key) {
        Key.DirectionLeft, Key.MediaRewind -> {
            viewModel.seekBy(-SEEK_MS)
            true
        }
        Key.DirectionRight, Key.MediaFastForward -> {
            viewModel.seekBy(SEEK_MS)
            true
        }
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
            viewModel.togglePlayPause()
            true
        }
        Key.DirectionUp, Key.ChannelUp, Key.MediaNext -> {
            viewModel.next()
            true
        }
        Key.DirectionDown, Key.ChannelDown, Key.MediaPrevious -> {
            viewModel.previous()
            true
        }
        else -> false
    }

/** Título y barra de posición de una película o un episodio; se muestran al pulsar teclas o mientras está en pausa. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun VodOverlay(
    title: String,
    playback: PlaybackState,
    activity: Long,
) {
    var recent by remember { mutableStateOf(true) }
    LaunchedEffect(activity, title) {
        recent = true
        delay(BANNER_MILLIS)
        recent = false
    }
    if (!recent && playback.isPlaying) return
    Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.BottomStart) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.75f)),
        ) {
            Column(
                Modifier.padding(horizontal = 24.dp, vertical = 16.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                )
                if (playback.durationMs > 0) {
                    TvProgressBar(playback.positionMs.toFloat() / playback.durationMs)
                    Text(
                        "${formatDuration(playback.positionMs)} / ${formatDuration(playback.durationMs)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
                Text(
                    stringResource(R.string.tv_player_vod_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
        }
    }
}

/** Teclas del mando con el reproductor a la vista; devuelve `true` si la tecla se ha consumido. */
private fun handleKey(
    key: Key,
    viewModel: PlayerViewModel,
    openList: () -> Unit,
): Boolean =
    when (key) {
        Key.DirectionUp, Key.ChannelUp -> {
            if (UP_IS_NEXT || key == Key.ChannelUp) viewModel.next() else viewModel.previous()
            true
        }
        Key.DirectionDown, Key.ChannelDown -> {
            if (UP_IS_NEXT || key == Key.ChannelDown) viewModel.previous() else viewModel.next()
            true
        }
        Key.MediaNext -> {
            viewModel.next()
            true
        }
        Key.MediaPrevious -> {
            viewModel.previous()
            true
        }
        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> {
            openList()
            true
        }
        Key.MediaPlayPause, Key.MediaPlay, Key.MediaPause -> {
            viewModel.togglePlayPause()
            true
        }
        else -> false
    }

/** Banner de información: aparece al cambiar de canal y se oculta a los 4 s. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ChannelBanner(
    channel: Channel?,
    nowNext: NowNext?,
    position: Int,
    total: Int,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(channel?.id) {
        if (channel == null) return@LaunchedEffect
        visible = true
        delay(BANNER_MILLIS)
        visible = false
    }
    if (!visible || channel == null) return
    Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.BottomStart) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.75f)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChannelLogo(channel.logoUrl, channel.name, size = 72.dp)
                Column {
                    channel.number?.let {
                        Text(
                            it.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                    Text(channel.name, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    nowNext?.now?.let { programme -> BannerProgramme(programme, nowNext.next) }
                    if (position > 0) {
                        Text(
                            stringResource(R.string.tv_player_position, position, total),
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }
            }
        }
    }
}

/** Programa actual del banner: título, horario y barra de progreso, y debajo el siguiente (REQ-TV-04). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun BannerProgramme(
    current: EpgProgramme,
    next: EpgProgramme?,
) {
    val nowMillis by rememberMinuteClock()
    Column(Modifier.width(BANNER_PROGRAMME_WIDTH)) {
        Text(
            current.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
        )
        Text(
            stringResource(
                R.string.tv_guide_time_range,
                formatClock(current.startMillis),
                formatClock(current.stopMillis),
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.7f),
        )
        TvProgressBar(current.progress(nowMillis), Modifier.padding(vertical = 6.dp))
        next?.let {
            Text(
                stringResource(R.string.tv_player_next, formatClock(it.startMillis), it.title),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

/** Lista de canales superpuesta a la derecha; OK sobre uno lo reproduce. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ChannelListOverlay(
    queue: List<Channel>,
    currentId: Long?,
    hasTracks: Boolean,
    onPick: (Int) -> Unit,
    onTracks: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = queue.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
    val listState =
        rememberLazyListState(
            initialFirstVisibleItemIndex = (current - 3).coerceAtLeast(0),
        )
    val currentFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { currentFocus.requestFocus() } }
    Surface(
        modifier = modifier.fillMaxHeight().width(520.dp),
        shape = RoundedCornerShape(0.dp),
        colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.85f)),
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.tv_player_channels), style = MaterialTheme.typography.headlineSmall)
            if (hasTracks) Button(onClick = onTracks) { Text(stringResource(R.string.tv_player_tracks)) }
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(queue, key = {
                    _,
                    channel,
                    ->
                    channel.id
                }) { index, channel ->
                    ListItem(
                        selected = index == current,
                        onClick = { onPick(index) },
                        modifier = if (index == current) Modifier.focusRequester(currentFocus) else Modifier,
                        leadingContent = { ChannelLogo(channel.logoUrl, channel.name, size = 40.dp) },
                        overlineContent = channel.number?.let { number -> { Text(number.toString()) } },
                        headlineContent = {
                            Text(
                                channel.name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
}

/** Reconexión en curso o error de reproducción con sus botones; el de reintentar recibe el foco. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun StatusPanel(
    state: PlayerUiState,
    onRetry: () -> Unit,
    onLeave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val playback = state.playback
    val failure = playback.failure
    val retryFocus = remember { FocusRequester() }
    LaunchedEffect(failure) { if (failure != null) runCatching { retryFocus.requestFocus() } }
    when {
        failure != null ->
            Surface(
                modifier = modifier,
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.8f)),
            ) {
                Column(
                    Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(failure.message(), style = MaterialTheme.typography.titleLarge, color = Color.White)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Button(onClick = onRetry, modifier = Modifier.focusRequester(retryFocus)) {
                            Text(stringResource(R.string.tv_player_retry))
                        }
                        Button(onClick = onLeave) { Text(stringResource(R.string.tv_back)) }
                    }
                }
            }
        playback.reconnectAttempt > 0 ->
            Surface(
                modifier = modifier,
                shape = RoundedCornerShape(16.dp),
                colors = SurfaceDefaults.colors(containerColor = Color.Black.copy(alpha = 0.7f)),
            ) {
                Text(
                    stringResource(R.string.tv_player_reconnecting, playback.reconnectAttempt),
                    modifier = Modifier.padding(24.dp),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                )
            }
    }
}

@Composable
private fun TracksDialog(
    state: PlayerUiState,
    onAudio: (String) -> Unit,
    onText: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val playback = state.playback
    val audioTitle = stringResource(R.string.tv_player_audio_tracks)
    val textTitle = stringResource(R.string.tv_player_text_tracks)
    val textOff = stringResource(R.string.tv_player_text_off)
    val actions =
        buildList {
            if (playback.audioTracks.size > 1) {
                playback.audioTracks.forEach { track ->
                    add(
                        DialogAction(
                            "$audioTitle: ${track.label}${if (track.selected) "  ✓" else ""}",
                        ) {
                            onAudio(track.id)
                            onDismiss()
                        },
                    )
                }
            }
            if (playback.textTracks.isNotEmpty()) {
                val none = !playback.textEnabled || playback.textTracks.none { it.selected }
                add(
                    DialogAction(
                        "$textTitle: $textOff${if (none) "  ✓" else ""}",
                    ) {
                        onText(null)
                        onDismiss()
                    },
                )
                playback.textTracks.forEach { track ->
                    val selected = playback.textEnabled && track.selected
                    add(
                        DialogAction(
                            "$textTitle: ${track.label}${if (selected) "  ✓" else ""}",
                        ) {
                            onText(track.id)
                            onDismiss()
                        },
                    )
                }
            }
            add(
                DialogAction(
                    stringResource(R.string.tv_player_close),
                    onDismiss,
                ),
            )
        }
    TvDialog(
        title = stringResource(R.string.tv_player_tracks),
        actions = actions,
        onDismiss = onDismiss,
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
