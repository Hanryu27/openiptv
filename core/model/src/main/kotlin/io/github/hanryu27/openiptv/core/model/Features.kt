package io.github.hanryu27.openiptv.core.model

/** Funciones que se pueden apagar al compilar sin borrar su código. */
object Features {
    /**
     * Guía de programación (D56): importación XMLTV, pestaña y panel Guía, programa actual y siguiente en las listas
     * y catch-up, que se elige desde la guía. Apagada en la 0.1.0 hasta que la importación funcione con listas reales.
     * Con `false` no se importa ninguna guía, así que sin programas tampoco salen el actual/siguiente ni el catch-up.
     */
    const val EPG = false
}
