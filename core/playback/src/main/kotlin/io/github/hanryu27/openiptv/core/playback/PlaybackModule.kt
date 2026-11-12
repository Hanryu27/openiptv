package io.github.hanryu27.openiptv.core.playback

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.hanryu27.openiptv.core.domain.playback.PlaybackController
import io.github.hanryu27.openiptv.core.playback.auto.AutoCatalog
import io.github.hanryu27.openiptv.core.playback.auto.RepositoryAutoCatalog

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {
    @Binds
    abstract fun playbackController(impl: MediaControllerPlaybackController): PlaybackController

    @Binds
    abstract fun autoCatalog(impl: RepositoryAutoCatalog): AutoCatalog
}
