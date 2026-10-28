package io.github.hanryu27.openiptv.core.parser.xmltv

import java.time.DateTimeException
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Fechas de XMLTV: `yyyyMMddHHmmss Z` (ver `docs/formatos.md`, sección 3). */
object XmlTvDates {
    /**
     * Pasa [value] a milisegundos UTC. Admite que falten los segundos, los minutos o la zona (se asume UTC) y que la
     * zona venga como `+0200`, `+02:00`, `Z`, `UTC` o `GMT`. Devuelve `null` si no es una fecha válida.
     */
    fun parse(value: String?): Long? {
        val text = value?.trim().orEmpty()
        val digits = text.takeWhile { it in '0'..'9' }
        if (digits.length !in VALID_LENGTHS) return null
        return try {
            val seconds =
                LocalDateTime
                    .of(
                        digits.substring(0, YEAR_END).toInt(),
                        digits.substring(YEAR_END, MONTH_END).toInt(),
                        digits.substring(MONTH_END, DAY_END).toInt(),
                        digits.field(DAY_END),
                        digits.field(HOUR_END),
                        digits.field(MINUTE_END),
                    ).toEpochSecond(ZoneOffset.UTC)
            (seconds - offsetSeconds(text.substring(digits.length).trim())) * MILLIS
        } catch (_: DateTimeException) {
            null
        }
    }

    /** Dos dígitos desde [start], o 0 si la fecha es más corta. */
    private fun String.field(start: Int): Int = if (length >= start + 2) substring(start, start + 2).toInt() else 0

    /** Desfase de una zona como `+0200` o `-03:30`; todo lo que no lo parece cuenta como UTC. */
    private fun offsetSeconds(zone: String): Int {
        val sign =
            when (zone.firstOrNull()) {
                '+' -> 1
                '-' -> -1
                else -> return 0
            }
        val digits = zone.drop(1).filter { it in '0'..'9' }
        if (digits.length != HHMM && digits.length != HH) return 0
        val hours = digits.substring(0, HH).toInt()
        val minutes = if (digits.length == HHMM) digits.substring(HH).toInt() else 0
        return sign * (hours * SECONDS_PER_HOUR + minutes * SECONDS_PER_MINUTE)
    }

    private val VALID_LENGTHS = setOf(8, 10, 12, 14)
    private const val YEAR_END = 4
    private const val MONTH_END = 6
    private const val DAY_END = 8
    private const val HOUR_END = 10
    private const val MINUTE_END = 12
    private const val HH = 2
    private const val HHMM = 4
    private const val SECONDS_PER_HOUR = 3_600
    private const val SECONDS_PER_MINUTE = 60
    private const val MILLIS = 1_000L
}
