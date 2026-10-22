package io.github.hanryu27.openiptv.feature.mobile

/**
 * Quita la pantalla de arriba, pero nunca la última: `NavDisplay` falla si la pila queda vacía, y cerrar la
 * aplicación es cosa del sistema, no de la navegación. Devuelve `true` si quitó algo.
 */
internal fun <T> MutableList<T>.popKeepingRoot(): Boolean {
    if (size <= 1) return false
    removeAt(lastIndex)
    return true
}
