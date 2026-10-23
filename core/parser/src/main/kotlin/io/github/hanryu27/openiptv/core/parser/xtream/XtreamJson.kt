package io.github.hanryu27.openiptv.core.parser.xtream

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromStream
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream

/** Lectura tolerante de JSON compartida por los parsers de la API de Xtream. */
internal object XtreamJson {
    val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

    @OptIn(ExperimentalSerializationApi::class)
    fun readObject(input: InputStream): JsonObject? = readElement(input) as? JsonObject

    fun readArray(input: InputStream): JsonArray? = readElement(input) as? JsonArray

    @OptIn(ExperimentalSerializationApi::class)
    fun readElement(input: InputStream): JsonElement? =
        try {
            json.decodeFromStream<JsonElement>(withoutBom(input))
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Envuelve [input] en un buffer y salta la marca BOM de UTF-8 si la hay. */
    fun withoutBom(input: InputStream): BufferedInputStream {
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
    fun startsWithArray(stream: BufferedInputStream): Boolean {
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
