package io.github.hanryu27.openiptv.core.parser.xmltv

enum class XmlEvent { START_TAG, END_TAG, TEXT, END_DOCUMENT }

/**
 * Lector XML de avance (pull) mínimo. `:core:parser` no depende de Android, así que el XML se lee a través de esta
 * interfaz: en la app la implementa `XmlPullParser` de Android y en los tests, StAX de la JVM.
 *
 * Las implementaciones no deben resolver entidades externas ni DTD (un fichero de EPG no es de confianza).
 */
interface XmlReader {
    /** Avanza al siguiente evento. Los textos pueden llegar partidos en varios eventos [XmlEvent.TEXT]. */
    fun next(): XmlEvent

    /** Nombre local de la etiqueta del último [XmlEvent.START_TAG] o [XmlEvent.END_TAG]. */
    val name: String

    /** Contenido del último [XmlEvent.TEXT]. */
    val text: String

    /** Valor del atributo [name] de la etiqueta de inicio actual, o `null` si no lo tiene. */
    fun attribute(name: String): String?
}
