package io.github.hanryu27.openiptv.core.playback

import android.app.PendingIntent
import android.content.Intent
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
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import io.github.hanryu27.openiptv.core.data.repo.ChannelRepository
import io.github.hanryu27.openiptv.core.data.repo.RecentsRepository
import io.github.hanryu27.openiptv.core.data.repo.SourceRepository
import io.github.hanryu27.openiptv.core.data.repo.StreamUrlResolver
import io.github.hanryu27.openiptv.core.model.CatchupRequest
import io.github.hanryu27.openiptv.core.model.CatchupWindow
import io.github.hanryu27.openiptv.core.model.PlaybackFailure
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.VodRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

    @Inject lateinit var channels: ChannelRepository

    @Inject lateinit var sources: SourceRepository

    @Inject lateinit var recents: RecentsRepository

    @Inject lateinit var streamUrls: StreamUrlResolver

    private var session: MediaLibrarySession? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var pendingRetry: Runnable? = null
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
        session =
            MediaLibrarySession
                .Builder(this, player, SessionCallback())
                .setSessionActivity(openAppIntent())
                .build()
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
            recovery.onItemChanged()
            val id = mediaItem?.mediaId?.toLongOrNull() ?: return
            scope.launch { channels.getChannel(id)?.let { recents.record(it) } }
        }
    }

    private inner class SessionCallback : MediaLibrarySession.Callback {
        /** Solo aceptamos a la propia app y a controladores de confianza del sistema (notificación, Auto). */
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult =
            if (controller.packageName == packageName || controller.isTrusted) {
                MediaSession.ConnectionResult.accept(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS,
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS,
                )
            } else {
                MediaSession.ConnectionResult.reject()
            }

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> =
            scope.future {
                val channelIds =
                    mediaItems.mapNotNull { item ->
                        CatchupRequest.parse(item.mediaId)?.channelId
                            ?: if (VodRequest.isVod(item.mediaId)) null else item.mediaId.toLongOrNull()
                    }
                val channelsById = channels.getChannels(channelIds).associateBy { it.id }
                val sourceById = HashMap<Long, Source?>()

                suspend fun source(id: Long) = sourceById.getOrPut(id) { sources.getSource(id) }

                val now = System.currentTimeMillis()
                mediaItems
                    .mapNotNull { item ->
                        val vod = VodRequest.parse(item.mediaId)
                        val catchup = CatchupRequest.parse(item.mediaId)
                        when {
                            // Si la cuenta no tiene contraseña o el canal no tiene catch-up, no hay URL: no se reproduce.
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
}
