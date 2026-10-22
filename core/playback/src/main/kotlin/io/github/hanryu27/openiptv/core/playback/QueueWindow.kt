package io.github.hanryu27.openiptv.core.playback

/** Cambios que hay que aplicar a la cola del reproductor para desplazar la ventana (ver [QueueWindow.slide]). */
internal data class Slide<T>(
    /** Elementos a insertar al principio de la cola. */
    val prepend: List<T> = emptyList(),
    /** Elementos a quitar del principio, después de insertar. */
    val removeFirst: Int = 0,
    /** Elementos a añadir al final de la cola. */
    val append: List<T> = emptyList(),
    /** Elementos a quitar del final, después de insertar. */
    val removeLast: Int = 0,
)

/**
 * Ventana deslizante sobre una lista larga de canales. Cargar en el reproductor miles de elementos tendría un
 * coste alto (resolverlos en la base de datos, pasarlos por IPC, un `MediaSource` por cada uno), así que solo
 * hay [2 * radius + 1] a la vez; cuando el canal actual se acerca a un extremo se añaden los siguientes por ese
 * lado y se descartan los más lejanos del otro. Para el usuario es como tener la lista entera.
 */
internal class QueueWindow<T>(
    val full: List<T>,
    private val radius: Int = DEFAULT_RADIUS,
    private val margin: Int = DEFAULT_MARGIN,
) {
    private var start = 0
    private var end = 0

    private val size get() = end - start

    /** Abre la ventana alrededor de [index] y devuelve su contenido inicial. */
    fun open(index: Int): List<T> {
        start = (index - radius).coerceAtLeast(0)
        end = minOf(full.size, index + radius + 1)
        return full.subList(start, end)
    }

    /** Posición en la ventana del elemento [fullIndex] de la lista completa. */
    fun windowIndexOf(fullIndex: Int): Int = fullIndex - start

    /** Posición en la lista completa del elemento [windowIndex] de la ventana. */
    fun fullIndexOf(windowIndex: Int): Int = start + windowIndex

    /**
     * Cambios necesarios ahora que el reproductor está en [windowIndex], o `null` si la ventana aún tiene margen.
     * Nunca se descarta el elemento actual.
     */
    fun slide(windowIndex: Int): Slide<T>? =
        when {
            size - 1 - windowIndex < margin && end < full.size -> slideForward(windowIndex)
            windowIndex < margin && start > 0 -> slideBackward(windowIndex)
            else -> null
        }

    private fun slideForward(windowIndex: Int): Slide<T> {
        val newEnd = minOf(full.size, end + radius)
        val append = full.subList(end, newEnd)
        end = newEnd
        val removeFirst = (size - (2 * radius + 1)).coerceIn(0, windowIndex)
        start += removeFirst
        return Slide(append = append, removeFirst = removeFirst)
    }

    private fun slideBackward(windowIndex: Int): Slide<T> {
        val newStart = (start - radius).coerceAtLeast(0)
        val prepend = full.subList(newStart, start)
        start = newStart
        val currentAfter = windowIndex + prepend.size
        val removeLast = (size - (2 * radius + 1)).coerceIn(0, size - 1 - currentAfter)
        end -= removeLast
        return Slide(prepend = prepend, removeLast = removeLast)
    }

    companion object {
        const val DEFAULT_RADIUS = 100
        const val DEFAULT_MARGIN = 20
    }
}
