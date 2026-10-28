package io.github.hanryu27.openiptv.core.parser.xmltv

import java.io.BufferedInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/**
 * Parser de XMLTV en streaming (ver `docs/formatos.md`, sección 3). Emite los canales y los programas a medida que
 * los lee, sin construir el documento, de modo que un fichero de cientos de megas no agota la memoria (REQ-EPG-02).
 *
 * Los programas sin canal, sin hora de inicio o fin válidas o sin título se saltan. Si se indica [window], también
 * los que quedan fuera de ella (REQ-EPG-03). Las horas se devuelven en UTC; el desfase `tvg-shift` lo aplica quien
 * consulta, porque depende del canal de la lista y no del fichero.
 */
object XmlTvParser {
    /** La secuencia es de un solo uso y [reader] debe seguir abierto hasta consumirla. */
    fun parse(
        reader: XmlReader,
        window: TimeWindow? = null,
    ): Sequence<XmlTvItem> =
        sequence {
            var event = reader.next()
            while (event != XmlEvent.END_DOCUMENT) {
                if (event == XmlEvent.START_TAG) {
                    val item =
                        when (reader.name) {
                            "channel" -> readChannel(reader)
                            "programme" -> readProgramme(reader, window)
                            else -> null
                        }
                    if (item != null) yield(item)
                }
                event = reader.next()
            }
        }.constrainOnce()

    /**
     * Abre [input] descomprimiéndolo si empieza por los bytes mágicos de gzip (`1F 8B`), con independencia de la
     * extensión del fichero o de la URL.
     */
    fun openMaybeGzip(input: InputStream): InputStream {
        val stream = if (input is BufferedInputStream) input else BufferedInputStream(input)
        stream.mark(GZIP_MAGIC.size)
        val head = ByteArray(GZIP_MAGIC.size)
        val read = readUpTo(stream, head)
        stream.reset()
        return if (read == GZIP_MAGIC.size && head.contentEquals(GZIP_MAGIC)) GZIPInputStream(stream) else stream
    }

    private fun readChannel(reader: XmlReader): XmlTvChannel? {
        val id = reader.attribute("id")?.trim().orEmpty()
        val names = ArrayList<String>(2)
        var icon: String? = null
        forEachChild(reader) { child ->
            when (child.name) {
                "display-name" -> child.text?.let(names::add)
                "icon" -> if (icon == null) icon = child.src
            }
        }
        return if (id.isEmpty()) null else XmlTvChannel(id, names, icon)
    }

    private fun readProgramme(
        reader: XmlReader,
        window: TimeWindow?,
    ): XmlTvProgramme? {
        val channel = reader.attribute("channel")?.trim().orEmpty()
        val start = XmlTvDates.parse(reader.attribute("start"))
        val stop = XmlTvDates.parse(reader.attribute("stop"))
        var title: String? = null
        var description: String? = null
        var category: String? = null
        // Con varios idiomas se queda el primero de cada tipo.
        forEachChild(reader) { child ->
            when (child.name) {
                "title" -> if (title == null) title = child.text
                "desc" -> if (description == null) description = child.text
                "category" -> if (category == null) category = child.text
            }
        }
        val valid = channel.isNotEmpty() && title != null && start != null && stop != null && stop > start
        if (!valid || window?.overlaps(start, stop) == false) return null
        return XmlTvProgramme(channel, start, stop, title!!, description, category)
    }

    /** Hijo directo de un elemento: su nombre, su texto recortado (o `null` si está vacío) y su atributo `src`. */
    private class Child(
        val name: String,
        val text: String?,
        val src: String?,
    )

    /**
     * Recorre el elemento cuya etiqueta de inicio acaba de leerse hasta su cierre y llama a [visit] con cada hijo
     * directo; los elementos anidados más hondos solo aportan texto a su ancestro, que aquí se ignora.
     */
    private fun forEachChild(
        reader: XmlReader,
        visit: (Child) -> Unit,
    ) {
        var depth = 1
        var name = ""
        var src: String? = null
        val text = StringBuilder()
        while (depth > 0) {
            when (reader.next()) {
                XmlEvent.START_TAG -> {
                    depth++
                    if (depth == CHILD_DEPTH) {
                        name = reader.name
                        src = reader.attribute("src")?.trim()?.ifEmpty { null }
                        text.setLength(0)
                    }
                }
                XmlEvent.TEXT -> if (depth == CHILD_DEPTH) text.append(reader.text)
                XmlEvent.END_TAG -> {
                    if (depth == CHILD_DEPTH) visit(Child(name, text.toString().trim().ifEmpty { null }, src))
                    depth--
                }
                XmlEvent.END_DOCUMENT -> depth = 0
            }
        }
    }

    private val GZIP_MAGIC = byteArrayOf(0x1F, 0x8B.toByte())
    private const val CHILD_DEPTH = 2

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
}
