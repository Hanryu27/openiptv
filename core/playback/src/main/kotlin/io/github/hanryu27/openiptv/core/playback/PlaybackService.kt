package io.github.hanryu27.openiptv.core.playback

import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import io.github.hanryu27.openiptv.core.data.repo.DefaultChannelRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultEpgRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultRecentsRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultSourceRepository
import io.github.hanryu27.openiptv.core.data.repo.StreamUrlResolver
import io.github.hanryu27.openiptv.core.data.settings.DefaultSettingsRepository
import io.github.hanryu27.openiptv.core.model.CatchupRequest
import io.github.hanryu27.openiptv.core.model.CatchupWindow
import io.github.hanryu27.openiptv.core.model.PlaybackFailure
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.VodRequest
import io.github.hanryu27.openiptv.core.playback.auto.AutoLibrary
import io.github.hanryu27.openiptv.core.playback.auto.CarAudioOnly
import io.github.hanryu27.openiptv.core.playback.auto.CarDataWarning
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import javax.inject.Inject

/**
 * Servicio de reproducción: un `ExoPlayer` y una `MediaLibrarySession` que atienden a todas las interfaces.
 * Las pantallas lo controlan siempre a través de un `MediaController`.
 */
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {
    @Inject lateinit var client: OkHttpClient

    @Inject lateinit var channels: DefaultChannelRepository

    @Inject lateinit var sources: DefaultSourceRepository

    @Inject lateinit var recents: DefaultRecentsRepository

    @Inject lateinit var streamUrls: StreamUrlResolver

    @Inject lateinit var autoLibrary: AutoLibrary

    @Inject lateinit var epg: DefaultEpgRepository

    @Inject lateinit var settings: DefaultSettingsRepository

    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var pendingRetry: Runnable? = null

    /** El elemento que suena; una sustitución del mismo (para poner el programa actual) no es un cambio de canal. */
    private var currentMediaId: String? = null
    private var programmeJob: Job? = null
    private lateinit var carAudioOnly: CarAudioOnly
    private lateinit var carDataWarning: CarDataWarning
    private val recovery =
        ConnectionRecovery(
            policy = ReconnectPolicy(),
            schedule = { delayMs, action ->
                val runnable = Runnable(action)
                pendingRetry = runnable
                handler.postDelayed(runnable, delayMs)
            },
            cancelScheduled = {
                pendingRetry?.let(handler::removeCallbacks)
                pendingRetry = null
            },
            retry = { session?.player?.prepare() },
            publish = ::publish,
        )

    override fun onCreate() {
        super.onCreate()
        val player = buildPlayer()
        player.addListener(PlayerListener(player))
        carDataWarning =
            CarDataWarning(
                isMetered = { getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == true },
                alreadyShown = { settings.carDataWarningShown.first() },
                markShown = { settings.setCarDataWarningShown(true) },
            )
        carAudioOnly =
            CarAudioOnly(
                isVideoDisabled = { C.TRACK_TYPE_VIDEO in player.trackSelectionParameters.disabledTrackTypes },
                setVideoDisabled = { disabled ->
                    player.trackSelectionParameters =
                        player.trackSelectionParameters
                            .buildUpon()
                            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
                            .build()
                },
            )
        session =
            MediaLibrarySession
                .Builder(this, player, SessionCallback())
                .setSessionActivity(openAppIntent())
                .build()
        // Android Auto guarda las listas que ya ha abierto: se le avisa cuando cambian (p. ej. otra fuente activa).
        scope.launch {
            autoLibrary.changes().collect { node ->
                val count = autoLibrary.children(node, labels(), 0, Int.MAX_VALUE)?.size ?: 0
                session?.notifyChildrenChanged(node, count, null)
            }
        }
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider
                .Builder(this)
                .setChannelName(R.string.playback_channel_name)
                .build()
                .apply { setSmallIcon(R.drawable.ic_notification) },
        )
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    /** Si el usuario cierra la app desde recientes y no se está reproduciendo nada, el servicio se detiene. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        pendingRetry?.let(handler::removeCallbacks)
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private fun buildPlayer(): ExoPlayer =
        ExoPlayer
            .Builder(
                this,
                // Decodificadores del dispositivo; la extensión FFmpeg, si se añade, entra como respaldo.
                DefaultRenderersFactory(this)
                    .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                    .setEnableDecoderFallback(true),
            ).setMediaSourceFactory(HeaderAwareMediaSourceFactory(this, client))
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            ).setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

    private fun openAppIntent(): PendingIntent {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        return PendingIntent.getActivity(
            this,
            0,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun publish(
        attempt: Int,
        failure: PlaybackFailure?,
    ) {
        session?.setSessionExtras(SessionExtras.create(attempt, failure))
    }

    private inner class PlayerListener(
        private val player: Player,
    ) : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
                player.seekToDefaultPosition()
                player.prepare()
                return
            }
            recovery.onError(FailureClassifier.classify(error))
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) recovery.onReady()
        }

        override fun onMediaItemTransition(
            mediaItem: MediaItem?,
            reason: Int,
        ) {
            if (mediaItem?.mediaId == currentMediaId) return
            currentMediaId = mediaItem?.mediaId
            recovery.onItemChanged()
            programmeJob?.cancel()
            val id = mediaItem?.mediaId?.toLongOrNull() ?: return
            scope.launch { channels.getChannel(id)?.let { recents.record(it) } }
            programmeJob = scope.launch { showProgrammes(player, id) }
        }
    }

    /** Pone en los metadatos del canal [channelId] el programa que se emite, y lo cambia cuando empieza otro. */
    private suspend fun showProgrammes(
        player: Player,
        channelId: Long,
    ) {
        val channel = channels.getChannel(channelId) ?: return
        epg
            .observeNowNext(channel)
            .map { it?.now?.title }
            .distinctUntilChanged()
            .collect { title ->
                val item = player.currentMediaItem?.takeIf { it.mediaId == channelId.toString() } ?: return@collect
                if (item.mediaMetadata.artist?.toString() == title) return@collect
                player.replaceMediaItem(player.currentMediaItemIndex, ChannelMediaItems.withProgramme(item, title))
            }
    }

    private inner class SessionCallback : MediaLibrarySession.Callback {
        /** Solo aceptamos a la propia app y a controladores de confianza del sistema (ver [ControllerPolicy]). */
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            if (ControllerPolicy.accepts(controller.packageName, packageName, controller.isTrusted)) {
                MediaSession.ConnectionResult.accept(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS,
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS,
                )
            } else {
                MediaSession.ConnectionResult.reject()
            }

        /** Mientras el coche esté conectado no se dibuja vídeo (REQ-AUTO-03). */
        override fun onPostConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ) {
            if (ControllerPolicy.isCar(controller.packageName)) carAudioOnly.onCarConnected(controller)
        }

        override fun onDisconnected(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ) {
            if (ControllerPolicy.isCar(controller.packageName)) carAudioOnly.onCarDisconnected(controller)
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(autoLibrary.root(labels()), params))

        /**
         * El coche se suscribe a las listas que muestra para recibir `notifyChildrenChanged`. Sin esto Media3 intenta
         * `onGetItem` (que no hace falta aquí), anula la suscripción y los avisos de cambio se pierden.
         */
        override fun onSubscribe(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> =
            Futures.immediateFuture(
                if (AutoLibrary.isNode(parentId)) {
                    LibraryResult.ofVoid()
                } else {
                    LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                },
            )

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            scope.future {
                val rootLimit =
                    params?.extras?.getInt(MediaConstants.EXTRAS_KEY_ROOT_CHILDREN_LIMIT, 0)?.takeIf { it > 0 }
                val children = autoLibrary.children(parentId, labels(), page, pageSize, rootLimit)
                if (children == null) {
                    LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                } else {
                    LibraryResult.ofItemList(children, params)
                }
            }

        /**
         * Un canal elegido en el coche se reproduce con su lista como cola, para que anterior y siguiente cambien de
         * canal (como el zapping del móvil). El resto de peticiones se resuelven tal cual.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            scope.future {
                if (ControllerPolicy.isCar(controller.packageName) && carDataWarning.shouldWarn()) {
                    mediaSession.sendError(
                        controller,
                        SessionError(SessionError.ERROR_UNKNOWN, getString(R.string.auto_data_warning)),
                    )
                }
                val search = mediaItems.singleOrNull()?.requestMetadata?.searchQuery
                if (search != null) {
                    // "Pon <canal> en OpenIPTV" (REQ-AUTO-04): el canal más parecido, con el resto como cola.
                    val (found, index) =
                        autoLibrary.bestMatch(search) ?: return@future noMatch(mediaSession, controller, search)
                    val resolved = resolve(found.map(ChannelMediaItems::request))
                    val wanted = found[index].id.toString()
                    val start = resolved.indexOfFirst { it.mediaId == wanted }.takeIf { it >= 0 } ?: 0
                    return@future MediaSession.MediaItemsWithStartPosition(resolved, start, C.TIME_UNSET)
                }
                val single = mediaItems.singleOrNull()?.mediaId?.toLongOrNull()
                val queue =
                    single
                        ?.takeIf {
                            ControllerPolicy.isCar(
                                controller.packageName,
                            )
                        }?.let(autoLibrary::queueFor)
                if (queue != null) {
                    val (channelsInList, index) = queue
                    val resolved = resolve(channelsInList.map(ChannelMediaItems::request))
                    val start = resolved.indexOfFirst { it.mediaId == single.toString() }.takeIf { it >= 0 } ?: index
                    MediaSession.MediaItemsWithStartPosition(resolved, start, C.TIME_UNSET)
                } else {
                    MediaSession.MediaItemsWithStartPosition(resolve(mediaItems), startIndex, startPositionMs)
                }
            }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<Void>> =
            scope.future {
                session.notifySearchResultChanged(browser, query, autoLibrary.search(query).size, params)
                LibraryResult.ofVoid()
            }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            scope.future {
                val all = autoLibrary.search(query)
                val from = if (pageSize > 0 && page >= 0) page * pageSize else 0
                val shown = if (pageSize > 0) all.drop(from).take(pageSize) else all
                LibraryResult.ofItemList(shown, params)
            }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future { resolve(mediaItems) }
    }

    /**
     * Ningún canal se parece a lo que se ha pedido: se avisa al coche (lo muestra como mensaje) y la petición falla,
     * así que lo que estuviera sonando sigue igual.
     */
    private fun noMatch(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        query: String,
    ): MediaSession.MediaItemsWithStartPosition {
        session.sendError(
            controller,
            SessionError(SessionError.ERROR_BAD_VALUE, getString(R.string.auto_no_match, query)),
        )
        throw UnsupportedOperationException("No channel matches the search")
    }

    private fun labels() =
        AutoLibrary.Labels(
            root = getString(R.string.auto_root),
            favorites = getString(R.string.auto_favorites),
            recents = getString(R.string.auto_recents),
            groups = getString(R.string.auto_groups),
        )

    /** Completa los elementos que llegan solo con su `mediaId` con la URL real y las cabeceras. */
    private suspend fun resolve(mediaItems: List<MediaItem>): MutableList<MediaItem> {
        val channelIds =
            mediaItems.mapNotNull { item ->
                CatchupRequest.parse(item.mediaId)?.channelId
                    ?: if (VodRequest.isVod(item.mediaId)) null else item.mediaId.toLongOrNull()
            }
        val channelsById = channels.getChannels(channelIds).associateBy { it.id }
        val sourceById = HashMap<Long, Source?>()

        suspend fun source(id: Long) = sourceById.getOrPut(id) { sources.getSource(id) }

        val now = System.currentTimeMillis()
        return mediaItems
            .mapNotNull { item ->
                val vod = VodRequest.parse(item.mediaId)
                val catchup = CatchupRequest.parse(item.mediaId)
                when {
                    // Sin contraseña o sin catch-up no hay URL: no se reproduce.
                    vod != null -> {
                        val src = source(vod.sourceId)
                        streamUrls.resolveVod(vod, src)?.let { ChannelMediaItems.playable(item, it, src) }
                    }
                    catchup != null -> {
                        val channel = channelsById[catchup.channelId] ?: return@mapNotNull null
                        val src = source(channel.sourceId)
                        val window = CatchupWindow(catchup.startMillis, catchup.stopMillis, now)
                        streamUrls.resolveCatchup(channel, src, window)?.let {
                            ChannelMediaItems.playable(item, it, src, channel.headers)
                        }
                    }
                    else -> {
                        val channel = channelsById[item.mediaId.toLongOrNull()] ?: return@mapNotNull null
                        val src = source(channel.sourceId)
                        streamUrls.resolve(channel, src)?.let { url ->
                            ChannelMediaItems.playable(channel.copy(streamUrl = url), src)
                        }
                    }
                }
            }.toMutableList()
    }
}
