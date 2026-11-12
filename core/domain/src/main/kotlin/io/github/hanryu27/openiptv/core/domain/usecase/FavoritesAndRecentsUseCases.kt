package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.domain.repository.FavoritesRepository
import io.github.hanryu27.openiptv.core.domain.repository.RecentsRepository
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelRef
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveFavoritesUseCase
    @Inject
    constructor(
        private val favorites: FavoritesRepository,
    ) {
        operator fun invoke(): Flow<List<Channel>> = favorites.observe()
    }

class ObserveFavoriteRefsUseCase
    @Inject
    constructor(
        private val favorites: FavoritesRepository,
    ) {
        operator fun invoke(): Flow<Set<ChannelRef>> = favorites.observeRefs()
    }

class ToggleFavoriteUseCase
    @Inject
    constructor(
        private val favorites: FavoritesRepository,
    ) {
        suspend operator fun invoke(channel: Channel) = favorites.toggle(channel)
    }

class ReorderFavoritesUseCase
    @Inject
    constructor(
        private val favorites: FavoritesRepository,
    ) {
        /** Mueve el favorito de [from] a [to] dentro de [current] y guarda el nuevo orden. */
        suspend operator fun invoke(
            current: List<Channel>,
            from: Int,
            to: Int,
        ) {
            if (from !in current.indices || to !in current.indices || from == to) return
            val reordered = current.toMutableList().apply { add(to, removeAt(from)) }
            favorites.reorder(reordered)
        }
    }

class ObserveRecentsUseCase
    @Inject
    constructor(
        private val recents: RecentsRepository,
    ) {
        operator fun invoke(): Flow<List<Channel>> = recents.observe()
    }
