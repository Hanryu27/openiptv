package io.github.hanryu27.openiptv.core.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * La clave estable de los canales cambió (ahora incluye el nombre, ver `stableKeyOf`), así que las claves
 * guardadas dejan de valer. Los canales se pueden volver a descargar de sus listas; los favoritos y los
 * recientes, que apuntaban a las claves antiguas, se descartan. Los grupos se conservan, con los que el usuario
 * ocultó. Sin fecha de refresco, la app vuelve a importar cada fuente al arrancar (`refreshPending`).
 */
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DELETE FROM favorites")
            db.execSQL("DELETE FROM recents")
            db.execSQL("DELETE FROM channels")
            db.execSQL("UPDATE sources SET lastRefreshAt = NULL, lastError = NULL")
        }
    }
