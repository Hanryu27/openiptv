package io.github.hanryu27.openiptv.about

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.hanryu27.openiptv.core.domain.repository.AboutRepository

@Module
@InstallIn(SingletonComponent::class)
abstract class AboutModule {
    @Binds
    abstract fun aboutRepository(impl: DefaultAboutRepository): AboutRepository
}
