package io.github.hanryu27.openiptv.core.playback

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class PlaybackModule {
    @Binds
    abstract fun playbackController(impl: MediaControllerPlaybackController): PlaybackController
}
