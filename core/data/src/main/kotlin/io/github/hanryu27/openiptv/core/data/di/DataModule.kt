package io.github.hanryu27.openiptv.core.data.di

import android.content.ContentResolver
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.hanryu27.openiptv.core.data.db.MIGRATION_1_2
import io.github.hanryu27.openiptv.core.data.db.MIGRATION_2_3
import io.github.hanryu27.openiptv.core.data.db.MIGRATION_3_4
import io.github.hanryu27.openiptv.core.data.db.OpenIptvDatabase
import io.github.hanryu27.openiptv.core.data.epg.EpgClock
import io.github.hanryu27.openiptv.core.data.network.DefaultEpgOpener
import io.github.hanryu27.openiptv.core.data.network.DefaultPlaylistOpener
import io.github.hanryu27.openiptv.core.data.network.DefaultXtreamOpener
import io.github.hanryu27.openiptv.core.data.network.EpgOpener
import io.github.hanryu27.openiptv.core.data.network.HttpsDowngradeGuard
import io.github.hanryu27.openiptv.core.data.network.LocalNetworkGuard
import io.github.hanryu27.openiptv.core.data.network.PlaylistOpener
import io.github.hanryu27.openiptv.core.data.network.XtreamOpener
import io.github.hanryu27.openiptv.core.data.secret.KeystoreSecretStore
import io.github.hanryu27.openiptv.core.data.secret.SecretStore
import io.github.hanryu27.openiptv.core.data.work.DisabledEpgScheduler
import io.github.hanryu27.openiptv.core.data.work.EpgScheduler
import io.github.hanryu27.openiptv.core.data.work.RefreshScheduler
import io.github.hanryu27.openiptv.core.data.work.WorkEpgScheduler
import io.github.hanryu27.openiptv.core.data.work.WorkRefreshScheduler
import io.github.hanryu27.openiptv.core.model.Features
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(
        @ApplicationContext context: Context,
    ): OpenIptvDatabase =
        Room
            .databaseBuilder(context, OpenIptvDatabase::class.java, OpenIptvDatabase.NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
            .build()

    @Provides
    @Singleton
    fun settingsStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    fun epgClock(): EpgClock = EpgClock { System.currentTimeMillis() }

    @Provides
    fun contentResolver(
        @ApplicationContext context: Context,
    ): ContentResolver = context.contentResolver

    /** Con la guía apagada (D56) no se programa ninguna importación. */
    @Provides
    fun epgScheduler(impl: WorkEpgScheduler): EpgScheduler = if (Features.EPG) impl else DisabledEpgScheduler

    /** Cliente compartido por la descarga de listas, la reproducción y la carga de logos. */
    @Provides
    @Singleton
    fun okHttpClient(
        @ApplicationContext context: Context,
    ): OkHttpClient {
        val localNetwork = LocalNetworkGuard(context)
        return OkHttpClient
            .Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addNetworkInterceptor(HttpsDowngradeGuard())
            .addInterceptor(localNetwork)
            .dns(localNetwork)
            .build()
    }

    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 30L
}

@Module
@InstallIn(SingletonComponent::class)
abstract class DataBindings {
    @Binds
    abstract fun playlistOpener(impl: DefaultPlaylistOpener): PlaylistOpener

    @Binds
    abstract fun xtreamOpener(impl: DefaultXtreamOpener): XtreamOpener

    @Binds
    abstract fun epgOpener(impl: DefaultEpgOpener): EpgOpener

    @Binds
    abstract fun secretStore(impl: KeystoreSecretStore): SecretStore

    @Binds
    abstract fun refreshScheduler(impl: WorkRefreshScheduler): RefreshScheduler
}
