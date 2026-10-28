package io.github.hanryu27.openiptv.core.model

/** Un programa de la guía, con las horas ya desplazadas por el `tvg-shift` del canal (milisegundos UTC). */
data class EpgProgramme(
    val title: String,
    val description: String?,
    val category: String?,
    val startMillis: Long,
    val stopMillis: Long,
) {
    fun isOn(nowMillis: Long): Boolean = nowMillis in startMillis until stopMillis

    /** Fracción emitida del programa en [nowMillis], entre 0 y 1. */
    fun progress(nowMillis: Long): Float {
        val length = stopMillis - startMillis
        if (length <= 0) return 0f
        return ((nowMillis - startMillis).toFloat() / length).coerceIn(0f, 1f)
    }
}

/** Lo que se emite ahora en un canal y lo siguiente (REQ-EPG-05). Cualquiera de los dos puede faltar. */
data class NowNext(
    val now: EpgProgramme?,
    val next: EpgProgramme?,
)
