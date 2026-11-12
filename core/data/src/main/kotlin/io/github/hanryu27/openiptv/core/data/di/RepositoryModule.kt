package io.github.hanryu27.openiptv.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.hanryu27.openiptv.core.data.backup.DefaultBackupRepository
import io.github.hanryu27.openiptv.core.data.catalog.DefaultListVideosRepository
import io.github.hanryu27.openiptv.core.data.catalog.DefaultXtreamCatalogRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultChannelRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultEpgRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultFavoritesRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultRecentsRepository
import io.github.hanryu27.openiptv.core.data.repo.DefaultSourceRepository
import io.github.hanryu27.openiptv.core.data.settings.DefaultSettingsRepository
import io.github.hanryu27.openiptv.core.domain.repository.BackupRepository
import io.github.hanryu27.openiptv.core.domain.repository.ChannelRepository
import io.github.hanryu27.openiptv.core.domain.repository.EpgRepository
import io.github.hanryu27.openiptv.core.domain.repository.FavoritesRepository
import io.github.hanryu27.openiptv.core.domain.repository.ListVideosRepository
import io.github.hanryu27.openiptv.core.domain.repository.RecentsRepository
import io.github.hanryu27.openiptv.core.domain.repository.SettingsRepository
import io.github.hanryu27.openiptv.core.domain.repository.SourceRepository
import io.github.hanryu27.openiptv.core.domain.repository.XtreamCatalogRepository

/**
 * Une cada interfaz de repositorio de `:core:domain` con su implementación. Las implementaciones son `@Singleton`, así
 * que quien inyecta la clase concreta (`:core:playback`, `:app`) recibe la misma instancia.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun channels(impl: DefaultChannelRepository): ChannelRepository

    @Binds
    abstract fun sources(impl: DefaultSourceRepository): SourceRepository

    @Binds
    abstract fun epg(impl: DefaultEpgRepository): EpgRepository

    @Binds
    abstract fun favorites(impl: DefaultFavoritesRepository): FavoritesRepository

    @Binds
    abstract fun recents(impl: DefaultRecentsRepository): RecentsRepository

    @Binds
    abstract fun settings(impl: DefaultSettingsRepository): SettingsRepository

    @Binds
    abstract fun backup(impl: DefaultBackupRepository): BackupRepository

    @Binds
    abstract fun xtreamCatalog(impl: DefaultXtreamCatalogRepository): XtreamCatalogRepository

    @Binds
    abstract fun listVideos(impl: DefaultListVideosRepository): ListVideosRepository
}
