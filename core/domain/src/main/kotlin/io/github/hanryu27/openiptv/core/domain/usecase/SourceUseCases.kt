package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.domain.repository.SourceRepository
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.ImportException
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceDraft
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveSourcesUseCase
    @Inject
    constructor(
        private val sources: SourceRepository,
    ) {
        operator fun invoke(): Flow<List<Source>> = sources.observeSources()
    }

class GetSourceUseCase
    @Inject
    constructor(
        private val sources: SourceRepository,
    ) {
        suspend operator fun invoke(id: Long): Source? = sources.getSource(id)
    }

/** `true` si una cuenta Xtream tiene su contraseña guardada y utilizable. */
class HasSourcePasswordUseCase
    @Inject
    constructor(
        private val sources: SourceRepository,
    ) {
        operator fun invoke(source: Source): Boolean = sources.hasPassword(source)
    }

/** Resultado de guardar una fuente: ya existe con [sourceId], pero su importación pudo fallar. */
data class SaveSourceResult(
    val sourceId: Long,
    val importError: ImportError?,
)

/**
 * Crea o edita una fuente y descarga su lista. La fuente se conserva aunque la importación falle, de modo que
 * el usuario pueda corregir la dirección y volver a intentarlo.
 */
class SaveSourceUseCase
    @Inject
    constructor(
        private val sources: SourceRepository,
    ) {
        suspend operator fun invoke(
            id: Long?,
            draft: SourceDraft,
        ): SaveSourceResult {
            val sourceId =
                if (id == null) {
                    sources.add(draft)
                } else {
                    sources.update(id, draft)
                    id
                }
            val error =
                sources.refresh(sourceId).exceptionOrNull()?.let {
                    (it as? ImportException)?.error
                        ?: ImportError.Unknown
                }
            return SaveSourceResult(sourceId, error)
        }
    }

class RefreshSourceUseCase
    @Inject
    constructor(
        private val sources: SourceRepository,
    ) {
        suspend operator fun invoke(id: Long): ImportError? =
            sources.refresh(id).exceptionOrNull()?.let { (it as? ImportException)?.error ?: ImportError.Unknown }
    }

class DeleteSourceUseCase
    @Inject
    constructor(
        private val sources: SourceRepository,
    ) {
        suspend operator fun invoke(id: Long) = sources.delete(id)
    }
