package io.github.hanryu27.openiptv.core.data.epg

/** Reloj de la guía; se sustituye en las pruebas. */
fun interface EpgClock {
    fun now(): Long
}
