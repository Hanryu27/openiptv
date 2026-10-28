package io.github.hanryu27.openiptv.core.parser.xtream

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.DecodeSequenceMode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.decodeToSequence
import java.io.BufferedInputStream
import java.io.IOException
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
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    /**
     * Lee la respuesta de `player_api.php`. Devuelve `null` si no tiene `user_info` (no es una API Xtream).
     * Con credenciales erróneas muchos servidores responden `{"user_info":{"auth":0}}`.
     */
    fun parseAccount(input: InputStream): XtreamAccountInfo? {
        val root = readObject(input) ?: return null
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
        )
    }

    /** Lee `get_live_categories`. Una respuesta que no es una lista (error del servidor) da una lista vacía. */
    @OptIn(ExperimentalSerializationApi::class)
    fun parseCategories(input: InputStream): List<XtreamCategory> {
        val array = readArray(input) ?: return emptyList()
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
        val stream = withoutBom(input)
        if (!startsWithArray(stream)) return emptySequence()
        return json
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

    @OptIn(ExperimentalSerializationApi::class)
    private fun readObject(input: InputStream): JsonObject? = readElement(input) as? JsonObject

    private fun readArray(input: InputStream): JsonArray? = readElement(input) as? JsonArray

    @OptIn(ExperimentalSerializationApi::class)
    private fun readElement(input: InputStream): JsonElement? =
        try {
            json.decodeFromStream<JsonElement>(withoutBom(input))
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Envuelve [input] en un buffer y salta la marca BOM de UTF-8 si la hay. */
    private fun withoutBom(input: InputStream): BufferedInputStream {
        val stream = if (input is BufferedInputStream) input else BufferedInputStream(input)
        stream.mark(BOM.size)
        val head = ByteArray(BOM.size)
        val read = readUpTo(stream, head)
        if (read != BOM.size || !head.contentEquals(BOM)) stream.reset()
        return stream
    }

    /** Lee hasta llenar [buffer] o hasta el final; `InputStream.readNBytes` no existe en Android antes de la API 33. */
    private fun readUpTo(
        stream: InputStream,
        buffer: ByteArray,
    ): Int {
        var total = 0
        while (total < buffer.size) {
            val n = stream.read(buffer, total, buffer.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    /** Mira el primer carácter que no es un espacio sin consumirlo. */
    private fun startsWithArray(stream: BufferedInputStream): Boolean {
        stream.mark(PEEK_LIMIT)
        try {
            while (true) {
                val byte = stream.read()
                if (byte < 0) return false
                if (!byte.toChar().isWhitespace()) return byte == '['.code
            }
        } catch (_: IOException) {
            return false
        } finally {
            stream.reset()
        }
    }

    private const val PEEK_LIMIT = 1024
    private val BOM = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
}
