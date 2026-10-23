package io.github.hanryu27.openiptv.core.data.repo

import io.github.hanryu27.openiptv.core.data.secret.SecretStore
import io.github.hanryu27.openiptv.core.model.CatchupUrls
import io.github.hanryu27.openiptv.core.model.CatchupWindow
import io.github.hanryu27.openiptv.core.model.Channel
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceType
import io.github.hanryu27.openiptv.core.model.VodRequest
import io.github.hanryu27.openiptv.core.model.XtreamFormat
import io.github.hanryu27.openiptv.core.model.XtreamUrls
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Da la URL real de un canal. Para M3U es la guardada; para Xtream se construye con el usuario y la contraseña
 * descifrada, en el formato que pide la fuente y permite el servidor (REQ-XT-04). Solo la usa el servicio de
 * reproducción: la URL resultante no debe llegar a la UI ni a los logs.
 */
@Singleton
class StreamUrlResolver
    @Inject
    constructor(
        private val secrets: SecretStore,
    ) {
        /** La URL de [channel], o `null` si es de una cuenta Xtream cuya contraseña ya no está disponible. */
        fun resolve(
            channel: Channel,
            source: Source?,
        ): String? {
            if (source == null || source.type != SourceType.XTREAM) return channel.streamUrl
            val streamId = XtreamUrls.streamIdOf(channel.streamUrl) ?: return channel.streamUrl
            val password = source.credentialRef?.let(secrets::get) ?: return null
            val format = XtreamFormat.choose(source.outputFormat, source.account?.allowedFormats.orEmpty())
            return XtreamUrls.live(source.location, source.username.orEmpty(), password, streamId, format)
        }

        /** La URL de una película o un episodio, o `null` si la fuente no es Xtream o no tiene contraseña. */
        fun resolveVod(
            request: VodRequest,
            source: Source?,
        ): String? {
            if (source == null || source.type != SourceType.XTREAM) return null
            val password = source.credentialRef?.let(secrets::get) ?: return null
            return XtreamUrls.vod(source.location, source.username.orEmpty(), password, request)
        }

        /**
         * La URL para ver desde el principio el programa de [window] en [channel] (REQ-PLAY-09), o `null` si el canal
         * no tiene catch-up, falta la plantilla que su tipo necesita o la cuenta Xtream no tiene contraseña.
         */
        fun resolveCatchup(
            channel: Channel,
            source: Source?,
            window: CatchupWindow,
        ): String? {
            if (!CatchupUrls.supports(channel.catchupType)) return null
            if (source?.type == SourceType.XTREAM) {
                val streamId = XtreamUrls.streamIdOf(channel.streamUrl) ?: return null
                val password = source.credentialRef?.let(secrets::get) ?: return null
                val zone = source.account?.timezone?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneOffset.UTC
                return XtreamUrls.timeshift(
                    source.location,
                    source.username.orEmpty(),
                    password,
                    streamId,
                    window,
                    zone,
                )
            }
            val live = resolve(channel, source) ?: return null
            return CatchupUrls.build(channel.catchupType, live, channel.catchupSource, window)
        }
    }
