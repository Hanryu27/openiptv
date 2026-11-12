package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.domain.repository.BackupRepository
import io.github.hanryu27.openiptv.core.domain.repository.SourceRepository
import io.github.hanryu27.openiptv.core.model.BackupSummary
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

/** Escribe la copia de seguridad (fuentes, favoritos y ajustes, sin contraseñas de Xtream) en [out]. */
class ExportBackupUseCase
    @Inject
    constructor(
        private val backup: BackupRepository,
    ) {
        suspend operator fun invoke(out: OutputStream) = backup.export(out)
    }

/**
 * Añade a lo que ya hay el contenido de una copia y descarga las listas de las fuentes nuevas. Lanza
 * `BackupException` si el fichero no vale; los fallos de descarga quedan anotados en cada fuente.
 */
class ImportBackupUseCase
    @Inject
    constructor(
        private val backup: BackupRepository,
        private val sources: SourceRepository,
    ) {
        suspend operator fun invoke(input: InputStream): BackupSummary {
            val summary = backup.import(input)
            summary.newSourceIds.forEach { sources.refresh(it) }
            return summary
        }
    }
