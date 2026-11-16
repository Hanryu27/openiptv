package io.github.hanryu27.openiptv.core.domain.usecase

import io.github.hanryu27.openiptv.core.domain.repository.AboutRepository
import javax.inject.Inject

/** Versión, licencia, avisos y librerías de código abierto de la app (pantalla «Acerca de»). */
class GetAboutInfoUseCase
    @Inject
    constructor(
        private val about: AboutRepository,
    ) {
        suspend operator fun invoke() = about.about()
    }
