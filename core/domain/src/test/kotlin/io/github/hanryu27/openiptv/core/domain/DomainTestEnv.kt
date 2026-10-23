package io.github.hanryu27.openiptv.core.domain

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.media3.common.Player
import androidx.room.Room
import io.github.hanryu27.openiptv.core.data.backup.BackupRepository
import io.github.hanryu27.openiptv.core.data.catalog.ListVideosRepository
import io.github.hanryu27.openiptv.core.data.catalog.XtreamCatalogRepository
import io.github.hanryu27.openiptv.core.data.db.ChannelEntity
import io.github.hanryu27.openiptv.core.data.db.EpgChannelEntity
import io.github.hanryu27.openiptv.core.data.db.GroupEntity
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.db.ProgrammeEntity
import io.github.hanryu27.openiptv.core.data.db.SourceEntity
import io.github.hanryu27.openiptv.core.data.epg.EpgClock
import io.github.hanryu27.openiptv.core.data.epg.EpgLinker
import io.github.hanryu27.openiptv.core.data.importer.ChannelWriter
import io.github.hanryu27.openiptv.core.data.importer.PlaylistImporter
import io.github.hanryu27.openiptv.core.data.importer.XtreamImporter
import io.github.hanryu27.openiptv.core.data.network.PlaylistOpener
import io.github.hanryu27.openiptv.core.data.network.XtreamOpener
import io.github.hanryu27.openiptv.core.data.repo.ChannelRepository
import io.github.hanryu27.openiptv.core.data.repo.EpgRepository
import io.github.hanryu27.openiptv.core.data.repo.FavoritesRepository
import io.github.hanryu27.openiptv.core.data.repo.RecentsRepository
import io.github.hanryu27.openiptv.core.data.repo.SourceRepository
import io.github.hanryu27.openiptv.core.data.secret.InMemorySecretStore
import io.github.hanryu27.openiptv.core.data.settings.SettingsRepository
import io.github.hanryu27.openiptv.core.data.work.EpgScheduler
import io.github.hanryu27.openiptv.core.data.work.RefreshScheduler
import io.github.hanryu27.openiptv.core.domain.usecase.AudioOnlySettingsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.CinemaGroupsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.DeleteSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ExportBackupUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.GetProgrammesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.GetSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.HasSourcePasswordUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ImportBackupUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.LoadCatalogUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.LoadListVideosUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveChannelUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoriteRefsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveFavoritesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGroupChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGroupsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGuideBusyUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGuideVersionUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveNowNextUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSelectedSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSourcesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayCatchupUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.PlayVodUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.RefreshGuideUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.RefreshSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ReorderFavoritesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SaveSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SearchChannelsUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SelectSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SetGroupHiddenUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ToggleFavoriteUseCase
import io.github.hanryu27.openiptv.core.domain.viewmodel.BrowseViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.CatalogViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.FavoritesViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.GuideViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.MovieDetailViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.PlayerViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.SeriesDetailViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.SourceEditorViewModel
import io.github.hanryu27.openiptv.core.domain.viewmodel.SourcesViewModel
import io.github.hanryu27.openiptv.core.model.CatchupRequest
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.PlaybackState
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.VodRequest
import io.github.hanryu27.openiptv.core.model.normalizeForSearch
import io.github.hanryu27.openiptv.core.model.stableKeyOf
import io.github.hanryu27.openiptv.core.playback.PlaybackController
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.robolectric.RuntimeEnvironment
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/** `PlaybackController` que anota las órdenes recibidas. */
class FakePlaybackController : PlaybackController {
    override val state = MutableStateFlow(PlaybackState(connected = true))
    override val player: StateFlow<Player?> = MutableStateFlow(null)
    override val queue = MutableStateFlow<List<Channel>>(emptyList())
    val calls = mutableListOf<String>()

    override fun connect() {
        calls += "connect"
    }

    override fun disconnect() {
        calls += "disconnect"
    }

    override fun play(
        channels: List<Channel>,
        startIndex: Int,
    ) {
        queue.value = channels
        calls +=
            "play:${channels.map { it.name }}:$startIndex"
    }

    override fun playVod(
        requests: List<VodRequest>,
        startIndex: Int,
    ) {
        calls += "vod:${requests.map { it.title }}:$startIndex"
    }

    override fun playCatchup(request: CatchupRequest) {
        calls += "catchup:${request.channelId}:${request.title}"
    }

    override fun seekTo(positionMs: Long) {
        calls += "seekTo:$positionMs"
    }

    override fun seekBy(deltaMs: Long) {
        calls += "seekBy:$deltaMs"
    }

    override fun togglePlayPause() {
        calls += "toggle"
    }

    override fun next() {
        calls += "next"
    }

    override fun previous() {
        calls += "previous"
    }

    override fun retry() {
        calls += "retry"
    }

    override fun stop() {
        calls += "stop"
    }

    override fun setAudioOnly(audioOnly: Boolean) {
        calls += "audioOnly:$audioOnly"
        state.value = state.value.copy(audioOnly = audioOnly)
    }

    override fun selectAudioTrack(id: String) {
        calls += "audio:$id"
    }

    override fun selectTextTrack(id: String?) {
        calls += "text:$id"
    }
}

class FakeOpener : PlaylistOpener {
    var content: String = ""
    var error: ImportError? = null

    override suspend fun open(source: Source): InputStream {
        error?.let { throw ImportException(it) }
        return ByteArrayInputStream(content.toByteArray())
    }
}

class FakeXtreamOpener : XtreamOpener {
    /** Respuestas por acción; una clave `accion?param=valor` tiene prioridad para ese parámetro. */
    val api = mutableMapOf<String?, String>()
    val requests = mutableListOf<String>()

    override suspend fun api(
        source: Source,
        password: String,
        action: String?,
        params: Map<String, String>,
    ): InputStream {
        val withParams = action + params.entries.joinToString("&", prefix = "?") { "${it.key}=${it.value}" }
        requests += withParams
        val text = api[withParams] ?: api[action] ?: throw ImportException(ImportError.Unreachable)
        return ByteArrayInputStream(text.toByteArray())
    }

    override suspend fun guide(
        source: Source,
        password: String,
    ): InputStream = throw ImportException(ImportError.Unreachable)
}

class TestClock(
    var millis: Long = 1_792_670_400_000L,
) : EpgClock {
    override fun now(): Long = millis
}

class FakeEpgScheduler : EpgScheduler {
    val enqueued = mutableListOf<Long>()
    val busy = MutableStateFlow<Set<Long>>(emptySet())

    override fun enqueue(sourceId: Long) {
        enqueued += sourceId
    }

    override fun observeBusy(): Flow<Set<Long>> = busy
}

class DomainTestEnv {
    private val context: Context = RuntimeEnvironment.getApplication()
    val database: OpenIptvDatabase =
        Room.inMemoryDatabaseBuilder(context, OpenIptvDatabase::class.java).allowMainThreadQueries().build()
    val opener = FakeOpener()
    val playback = FakePlaybackController()
    private val scheduler =
        object : RefreshScheduler {
            override fun schedule(
                sourceId: Long,
                interval: RefreshInterval,
            ) = Unit

            override fun cancel(sourceId: Long) = Unit
        }

    val secrets = InMemorySecretStore()
    val xtreamOpener = FakeXtreamOpener()
    private val writer = ChannelWriter(database)
    private val linker = EpgLinker(database)
    private val xtreamImporter = XtreamImporter(context, database, xtreamOpener, secrets, writer, linker)
    private val importer = PlaylistImporter(context, database, opener, writer, xtreamImporter, linker)
    val guides = FakeEpgScheduler()
    val sourceRepository = SourceRepository(database, importer, scheduler, context.contentResolver, secrets, guides)
    val clock = TestClock()
    val epgRepository = EpgRepository(database, clock)
    val channelRepository = ChannelRepository(database)
    val favoritesRepository = FavoritesRepository(database)
    val recentsRepository = RecentsRepository(database)
    val settings =
        SettingsRepository(
            PreferenceDataStoreFactory.create {
                File.createTempFile("settings", ".preferences_pb", context.cacheDir).also { it.delete() }
            },
        )
    val backupRepository = BackupRepository(database, sourceRepository, settings)
    val catalogRepository = XtreamCatalogRepository(sourceRepository, xtreamOpener, secrets, clock)
    val listVideosRepository = ListVideosRepository(database, settings)

    private val playChannels = PlayChannelsUseCase(playback, settings)
    private val toggleFavorite = ToggleFavoriteUseCase(favoritesRepository)
    private val audioOnly = AudioOnlySettingsUseCase(settings)

    fun browseViewModel() =
        BrowseViewModel(
            ObserveSourcesUseCase(sourceRepository),
            ObserveSelectedSourceUseCase(settings),
            ObserveGroupsUseCase(channelRepository),
            ObserveGroupChannelsUseCase(channelRepository),
            SearchChannelsUseCase(channelRepository),
            ObserveFavoriteRefsUseCase(favoritesRepository),
            ObserveNowNextUseCase(epgRepository),
            CinemaGroupsUseCase(listVideosRepository),
            SelectSourceUseCase(settings),
            SetGroupHiddenUseCase(channelRepository),
            toggleFavorite,
            playChannels,
        )

    fun favoritesViewModel() =
        FavoritesViewModel(
            ObserveFavoritesUseCase(favoritesRepository),
            ObserveNowNextUseCase(epgRepository),
            toggleFavorite,
            ReorderFavoritesUseCase(favoritesRepository),
            playChannels,
        )

    fun playerViewModel() =
        PlayerViewModel(
            playback,
            ObserveChannelUseCase(channelRepository),
            ObserveNowNextUseCase(epgRepository),
            ObserveFavoriteRefsUseCase(favoritesRepository),
            toggleFavorite,
            audioOnly,
        )

    fun guideViewModel() =
        GuideViewModel(
            ObserveSourcesUseCase(sourceRepository),
            ObserveSelectedSourceUseCase(settings),
            ObserveGroupsUseCase(channelRepository),
            ObserveGroupChannelsUseCase(channelRepository),
            ObserveFavoritesUseCase(favoritesRepository),
            ObserveGuideVersionUseCase(epgRepository),
            GetProgrammesUseCase(epgRepository),
            playChannels,
            PlayCatchupUseCase(playback),
        )

    fun catalogViewModel() =
        CatalogViewModel(
            ObserveSourcesUseCase(sourceRepository),
            ObserveSelectedSourceUseCase(settings),
            LoadCatalogUseCase(catalogRepository),
            LoadListVideosUseCase(listVideosRepository),
            CinemaGroupsUseCase(listVideosRepository),
            playChannels,
        )

    fun movieDetailViewModel() = MovieDetailViewModel(LoadCatalogUseCase(catalogRepository), PlayVodUseCase(playback))

    fun seriesDetailViewModel() =
        SeriesDetailViewModel(
            LoadCatalogUseCase(catalogRepository),
            PlayVodUseCase(playback),
            LoadListVideosUseCase(listVideosRepository),
            playChannels,
        )

    fun sourcesViewModel() =
        SourcesViewModel(
            ObserveSourcesUseCase(sourceRepository),
            ObserveGuideBusyUseCase(sourceRepository),
            RefreshSourceUseCase(sourceRepository),
            RefreshGuideUseCase(sourceRepository),
            ExportBackupUseCase(backupRepository),
            ImportBackupUseCase(backupRepository, sourceRepository),
            DeleteSourceUseCase(sourceRepository),
        )

    fun sourceEditorViewModel() =
        SourceEditorViewModel(
            GetSourceUseCase(sourceRepository),
            SaveSourceUseCase(sourceRepository),
            HasSourcePasswordUseCase(sourceRepository),
        )

    fun refreshUseCase() = RefreshSourceUseCase(sourceRepository)

    fun deleteUseCase() = DeleteSourceUseCase(sourceRepository)

    /** Inserta una fuente con canales `(nombre, grupo)` directamente en la base de datos. */
    suspend fun seed(
        name: String,
        vararg channels: Pair<String, String>,
    ): Long {
        val sourceId =
            database.sourceDao().insert(
                SourceEntity(type = SourceType.M3U_URL.name, name = name, location = "https://example.com/$name.m3u"),
            )
        database.channelDao().insertAll(
            channels.mapIndexed { index, (channel, group) ->
                ChannelEntity(
                    sourceId = sourceId,
                    streamUrl = "http://h/$name/$index",
                    name = channel,
                    searchName = channel.normalizeForSearch(),
                    groupTitle = group,
                    sortIndex = index,
                    stableKey = stableKeyOf(null, channel, "http://h/$name/$index"),
                )
            },
        )
        database.groupDao().insertAll(
            channels.map { it.second }.distinct().mapIndexed { index, group -> GroupEntity(sourceId, group, index) },
        )
        return sourceId
    }

    /**
     * Da guía al canal [channelName] de [sourceId]: crea un canal de guía con los programas `(título, inicio, fin)` y
     * lo enlaza. Devuelve el `id` del canal de guía.
     */
    suspend fun seedGuide(
        sourceId: Long,
        channelName: String,
        vararg programmes: Triple<String, Long, Long>,
    ): Long {
        val epgId =
            database
                .epgDao()
                .insertChannels(
                    listOf(
                        EpgChannelEntity(
                            sourceId = sourceId,
                            xmltvId = channelName,
                            displayName = channelName,
                            batch = 1,
                        ),
                    ),
                ).single()
        database.epgDao().insertProgrammes(
            programmes.map { (title, start, stop) ->
                ProgrammeEntity(epgChannelId = epgId, start = start, stop = stop, title = title)
            },
        )
        val channel = database.channelDao().epgCandidates(sourceId).first { it.name == channelName }
        database.channelDao().setEpgChannel(channel.id, epgId)
        return epgId
    }

    fun close() = database.close()
}
