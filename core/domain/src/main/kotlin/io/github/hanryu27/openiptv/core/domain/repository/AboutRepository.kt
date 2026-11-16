package io.github.hanryu27.openiptv.core.domain.repository

import io.github.hanryu27.openiptv.core.model.AboutInfo

/** Datos de la pantalla «Acerca de». Los da `:app`, que es quien conoce la versión y empaqueta las licencias. */
interface AboutRepository {
    suspend fun about(): AboutInfo
}
