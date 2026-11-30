package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.domain.repository.ChannelRepository
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.ChannelGroup
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveGroupsUseCase
    @Inject
    constructor(
        private val channels: ChannelRepository,
    ) {
        operator fun invoke(sourceId: Long?): Flow<List<ChannelGroup>> = channels.observeGroups(sourceId)
    }

class ObserveGroupChannelsUseCase
    @Inject
    constructor(
        private val channels: ChannelRepository,
    ) {
        operator fun invoke(
            sourceId: Long?,
            group: String,
        ): Flow<List<Channel>> = channels.observeChannels(sourceId, group)
    }

/** Canales en directo de los grupos visibles: sin los de [vodGroups] (grupos de vídeo a la carta, D40). */
class ObserveLiveChannelsUseCase
    @Inject
    constructor(
        private val channels: ChannelRepository,
    ) {
        operator fun invoke(
            sourceId: Long?,
            vodGroups: Set<String>,
        ): Flow<List<Channel>> = channels.observeAllChannels(sourceId, vodGroups)
    }

class SearchChannelsUseCase
    @Inject
    constructor(
        private val channels: ChannelRepository,
    ) {
        operator fun invoke(
            query: String,
            sourceId: Long?,
        ): Flow<List<Channel>> = channels.search(query, sourceId)
    }

class SetGroupHiddenUseCase
    @Inject
    constructor(
        private val channels: ChannelRepository,
    ) {
        suspend operator fun invoke(
            sourceId: Long?,
            title: String,
            hidden: Boolean,
        ) = channels.setGroupHidden(sourceId, title, hidden)
    }

class GetChannelUseCase
    @Inject
    constructor(
        private val channels: ChannelRepository,
    ) {
        suspend operator fun invoke(id: Long): Channel? = channels.getChannel(id)
    }

class ObserveChannelUseCase
    @Inject
    constructor(
        private val channels: ChannelRepository,
    ) {
        operator fun invoke(id: Long): Flow<Channel?> = channels.observeChannel(id)
    }
