package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.BackupSummary
import java.io.InputStream
import java.io.OutputStream

/** Copia de seguridad de fuentes y ajustes. */
interface BackupRepository {
    suspend fun export(
        out: OutputStream,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun import(input: InputStream): BackupSummary
}
