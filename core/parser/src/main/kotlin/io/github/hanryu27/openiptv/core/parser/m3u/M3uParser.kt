package io.github.hanryu27.openiptv.core.parser.m3u

import java.io.BufferedReader
import java.io.InputStream
import java.io.Reader

/**
 * Parser tolerante de M3U/M3U8 extendido (ver `docs/formatos.md`, sección 1).
 *
 * Trabaja en streaming: lee línea a línea y emite los canales de forma perezosa. Las líneas inválidas se
 * saltan sin abortar el análisis.
 */
class M3uParser {
    /** Parsea [input] como UTF-8. */
    fun parse(
        input: InputStream,
        streamUrl: String? = null,
    ): M3uPlaylist = parse(input.bufferedReader(Charsets.UTF_8), streamUrl)

    /**
     * Parsea [reader]. [streamUrl] es la URL de la que se ha descargado el contenido y solo se usa si resulta
     * ser una playlist HLS, que se trata como un único canal.
     */
    fun parse(
        reader: Reader,
        streamUrl: String? = null,
    ): M3uPlaylist {
        val lines = LineSource(if (reader is BufferedReader) reader else BufferedReader(reader))
        val header = readHeader(lines)
        val hasHeader = lines.sawHeader
        val iterator = EntryIterator(lines)
        // Mirar el primer canal basta para decidir si es una lista o una playlist HLS: las etiquetas
        // `#EXT-X-` siempre aparecen antes de la primera URL.
        iterator.peek()
        if (iterator.hlsDetected) {
            val single = streamUrl?.let { M3uEntry(url = it, name = it.substringAfterLast('/').ifBlank { it }) }
            return M3uPlaylist(header, listOfNotNull(single).asSequence(), isHlsStream = true, hasHeader = hasHeader)
        }
        return M3uPlaylist(header, iterator.asSequence().constrainOnce(), hasHeader = hasHeader)
    }

    private fun readHeader(lines: LineSource): M3uHeader {
        while (true) {
            val line = lines.next() ?: return M3uHeader()
            if (line.isEmpty()) continue
            if (line.startsWith(EXTM3U, ignoreCase = true)) {
                lines.sawHeader = true
                val attributes = parseAttributes(line.substring(EXTM3U.length))
                val urls =
                    (attributes["url-tvg"] ?: attributes["x-tvg-url"])
                        .orEmpty()
                        .split(',')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                return M3uHeader(
                    epgUrls = urls,
                    tvgShift = attributes["tvg-shift"]?.toDoubleOrNull(),
                    catchup = attributes["catchup"].nonBlank(),
                    catchupDays = attributes["catchup-days"]?.trim()?.toIntOrNull(),
                    catchupSource = attributes["catchup-source"].nonBlank(),
                )
            }
            lines.pushBack(line)
            return M3uHeader()
        }
    }

    /** Líneas recortadas, sin BOM y con posibilidad de devolver una línea ya leída. */
    private class LineSource(
        private val reader: BufferedReader,
    ) {
        private var pending: String? = null
        private var first = true
        var sawHeader = false

        fun next(): String? {
            pending?.let {
                pending = null
                return it
            }
            var line = reader.readLine() ?: return null
            if (first) {
                first = false
                line = line.removePrefix(BOM)
            }
            return line.trim()
        }

        fun pushBack(line: String) {
            pending = line
        }
    }

    private class EntryIterator(
        private val lines: LineSource,
    ) : Iterator<M3uEntry> {
        var hlsDetected = false
            private set

        private var buffered: M3uEntry? = null
        private var finished = false
        private var emitted = false

        private var extInf: ExtInf? = null
        private var group: String? = null
        private var userAgent: String? = null
        private var referrer: String? = null

        fun peek(): M3uEntry? {
            if (buffered == null && !finished) buffered = advance()
            return buffered
        }

        override fun hasNext(): Boolean = peek() != null

        override fun next(): M3uEntry {
            val entry = peek() ?: throw NoSuchElementException()
            buffered = null
            return entry
        }

        private fun advance(): M3uEntry? {
            while (true) {
                val line = lines.next()
                if (line == null) {
                    finished = true
                    return null
                }
                val entry = handleLine(line)
                if (hlsDetected && !emitted) {
                    finished = true
                    return null
                }
                if (entry != null) {
                    emitted = true
                    return entry
                }
            }
        }

        private fun handleLine(line: String): M3uEntry? {
            when {
                line.isEmpty() -> Unit
                line.startsWith(EXTINF, ignoreCase = true) -> startExtInf(line)
                line.startsWith(EXTGRP, ignoreCase = true) -> group = line.substring(EXTGRP.length).nonBlank()
                line.startsWith(EXTVLCOPT, ignoreCase = true) -> readVlcOption(line.substring(EXTVLCOPT.length))
                line.startsWith(HLS_TAG_PREFIX) -> if (!emitted) hlsDetected = true
                line.startsWith('#') -> Unit
                isUrl(line) -> return buildEntry(line)
                else -> resetPending()
            }
            return null
        }

        private fun startExtInf(line: String) {
            resetPending()
            extInf = parseExtInf(line.substring(EXTINF.length)) ?: BROKEN_EXTINF
        }

        private fun readVlcOption(option: String) {
            val key = option.substringBefore('=').trim().lowercase()
            val value = option.substringAfter('=', "").trim().ifEmpty { null }
            when (key) {
                "http-user-agent" -> userAgent = value
                "http-referrer", "http-referer" -> referrer = value
            }
        }

        private fun buildEntry(url: String): M3uEntry? {
            val inf = extInf
            if (inf === BROKEN_EXTINF) {
                // The EXTINF describing this URL was malformed: drop the whole entry.
                resetPending()
                return null
            }
            val attributes = inf?.attributes.orEmpty()
            val tvgName = attributes["tvg-name"].nonBlank()
            val entry =
                M3uEntry(
                    url = url,
                    name = inf?.name.nonBlank() ?: tvgName ?: url,
                    tvgId = attributes["tvg-id"].nonBlank(),
                    tvgName = tvgName,
                    logoUrl = attributes["tvg-logo"].nonBlank(),
                    channelNumber = attributes["tvg-chno"]?.trim()?.toIntOrNull(),
                    tvgShift = attributes["tvg-shift"]?.trim()?.toDoubleOrNull(),
                    groupTitle = attributes["group-title"].nonBlank() ?: group,
                    catchup = attributes["catchup"].nonBlank(),
                    catchupDays = attributes["catchup-days"]?.trim()?.toIntOrNull(),
                    catchupSource = attributes["catchup-source"].nonBlank(),
                    userAgent =
                        userAgent
                            ?: attributes["http-user-agent"].nonBlank()
                            ?: attributes["user-agent"].nonBlank(),
                    referrer = referrer ?: attributes["http-referrer"].nonBlank(),
                )
            resetPending()
            return entry
        }

        private fun resetPending() {
            extInf = null
            group = null
            userAgent = null
            referrer = null
        }
    }

    private class ExtInf(
        val attributes: Map<String, String>,
        val name: String,
    )

    private companion object {
        const val BOM = ""
        const val EXTM3U = "#EXTM3U"
        const val EXTINF = "#EXTINF:"
        const val EXTGRP = "#EXTGRP:"
        const val EXTVLCOPT = "#EXTVLCOPT:"
        const val HLS_TAG_PREFIX = "#EXT-X-"

        val BROKEN_EXTINF = ExtInf(emptyMap(), "")

        private val SCHEME = Regex("^[A-Za-z][A-Za-z0-9+.-]*:.+")

        fun isUrl(line: String) = SCHEME.matches(line)

        fun String?.nonBlank(): String? = this?.trim()?.ifEmpty { null }

        /** [text] es lo que sigue a `#EXTINF:`. Devuelve `null` si la duración no es un número. */
        fun parseExtInf(text: String): ExtInf? {
            val durationEnd = text.indexOfFirst { it == ',' || it.isWhitespace() }.takeIf { it >= 0 } ?: text.length
            if (text.substring(0, durationEnd).toDoubleOrNull() == null) return null
            val rest = text.substring(durationEnd)
            val comma = lastCommaOutsideQuotes(rest)
            val attributesPart = if (comma < 0) rest else rest.substring(0, comma)
            val name = if (comma < 0) "" else rest.substring(comma + 1).trim()
            return ExtInf(parseAttributes(attributesPart), name)
        }

        /**
         * Una comilla solo abre un valor si sigue a `=`; así un apóstrofo suelto en un valor sin comillas o en
         * el nombre no desbalancea el resto de la línea.
         */
        fun lastCommaOutsideQuotes(text: String): Int {
            var quote: Char? = null
            var last = -1
            var previous = ' '
            for ((index, char) in text.withIndex()) {
                when {
                    quote != null -> if (char == quote) quote = null
                    (char == '"' || char == '\'') && previous == '=' -> quote = char
                    char == ',' -> last = index
                }
                if (!char.isWhitespace()) previous = char
            }
            return last
        }

        /** Atributos `clave="valor"`, `clave='valor'` o `clave=valor`; las claves se normalizan a minúsculas. */
        fun parseAttributes(text: String): Map<String, String> = AttributeScanner(text).readAll()
    }

    private class AttributeScanner(
        private val text: String,
    ) {
        private var pos = 0

        fun readAll(): Map<String, String> {
            val result = LinkedHashMap<String, String>()
            while (skipWhitespace()) {
                val key = readKey()
                if (pos < text.length && text[pos] == '=') {
                    pos++
                    val value = readValue()
                    if (key.isNotEmpty()) result[key] = value
                }
            }
            return result
        }

        /** Avanza hasta el siguiente carácter que no sea un espacio; `false` si se acabó el texto. */
        private fun skipWhitespace(): Boolean {
            while (pos < text.length && text[pos].isWhitespace()) pos++
            return pos < text.length
        }

        private fun readKey(): String {
            val start = pos
            while (pos < text.length && text[pos] != '=' && !text[pos].isWhitespace()) pos++
            return text.substring(start, pos).lowercase()
        }

        private fun readValue(): String {
            val quote = text.getOrNull(pos)?.takeIf { it == '"' || it == '\'' }
            return if (quote == null) readBare() else readQuoted(quote)
        }

        private fun readBare(): String {
            val start = pos
            while (pos < text.length && !text[pos].isWhitespace()) pos++
            return text.substring(start, pos)
        }

        private fun readQuoted(quote: Char): String {
            val end = text.indexOf(quote, pos + 1).takeIf { it >= 0 } ?: text.length
            val value = text.substring(pos + 1, end)
            pos = end + 1
            return value
        }
    }
}
