package io.github.hanryu27.openiptv.core.parser.xtream

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeToSequence
import java.io.InputStream

/**
 * Parser tolerante de la API de Xtream Codes (ver `docs/formatos.md`, sección 2).
 *
 * La API no está documentada y varía entre servidores: los números llegan a veces como texto y a veces como
 * número, y cualquier campo puede ser `null` o faltar. Por eso los campos se leen como [JsonElement] y se
 * convierten aquí, y los desconocidos se ignoran. Los canales se emiten en streaming, sin cargar la respuesta
 * entera: una cuenta puede tener decenas de miles.
 */
object XtreamParser {
    /**
     * Lee la respuesta de `player_api.php`. Devuelve `null` si no tiene `user_info` (no es una API Xtream).
     * Con credenciales erróneas muchos servidores responden `{"user_info":{"auth":0}}`.
     */
    fun parseAccount(input: InputStream): XtreamAccountInfo? {
        val root = XtreamJson.readObject(input) ?: return null
        val user = root["user_info"] as? JsonObject ?: return null
        val status = user["status"].text()
        val authenticated = user["auth"].flag() ?: (status != null)
        return XtreamAccountInfo(
            authenticated = authenticated,
            status = status,
            expiresAtEpochSeconds = user["exp_date"].number(),
            isTrial = user["is_trial"].flag() ?: false,
            activeConnections = user["active_cons"].number()?.toInt(),
            maxConnections = user["max_connections"].number()?.toInt(),
            allowedFormats = user["allowed_output_formats"].list().map { it.lowercase() },
            timezone = (root["server_info"] as? JsonObject)?.get("timezone").text(),
        )
    }

    /** Lee `get_live_categories`. Una respuesta que no es una lista (error del servidor) da una lista vacía. */
    @OptIn(ExperimentalSerializationApi::class)
    fun parseCategories(input: InputStream): List<XtreamCategory> {
        val array = XtreamJson.readArray(input) ?: return emptyList()
        return array.mapNotNull { element ->
            val item = element as? JsonObject ?: return@mapNotNull null
            val id = item["category_id"].text() ?: return@mapNotNull null
            XtreamCategory(id, item["category_name"].text().orEmpty())
        }
    }

    /**
     * Lee `get_live_streams` en streaming. Los elementos sin `stream_id` o sin nombre se saltan. La secuencia es
     * de un solo uso y [input] debe seguir abierto hasta consumirla. Si la respuesta no es una lista, está vacía.
     */
    @OptIn(ExperimentalSerializationApi::class)
    fun parseLiveStreams(input: InputStream): Sequence<XtreamLiveStream> {
        val stream = XtreamJson.withoutBom(input)
        if (!XtreamJson.startsWithArray(stream)) return emptySequence()
        return XtreamJson.json
            .decodeToSequence<RawStream>(stream, DecodeSequenceMode.ARRAY_WRAPPED)
            .mapNotNull { it.toStream() }
            .constrainOnce()
    }

    @Serializable
    private data class RawStream(
        val num: JsonElement? = null,
        val name: JsonElement? = null,
        @SerialName("stream_id") val streamId: JsonElement? = null,
        @SerialName("stream_icon") val streamIcon: JsonElement? = null,
        @SerialName("epg_channel_id") val epgChannelId: JsonElement? = null,
        @SerialName("category_id") val categoryId: JsonElement? = null,
        @SerialName("tv_archive") val tvArchive: JsonElement? = null,
        @SerialName("tv_archive_duration") val tvArchiveDuration: JsonElement? = null,
    ) {
        fun toStream(): XtreamLiveStream? {
            val id = streamId.number() ?: return null
            val title = name.text() ?: return null
            return XtreamLiveStream(
                streamId = id,
                name = title,
                number = num.number()?.toInt(),
                iconUrl = streamIcon.text(),
                epgChannelId = epgChannelId.text(),
                categoryId = categoryId.text(),
                hasArchive = (tvArchive.number() ?: 0L) > 0L,
                archiveDays = tvArchiveDuration.number()?.toInt()?.takeIf { it > 0 },
            )
        }
    }
}
