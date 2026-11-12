package io.github.hanryu27.openiptv.core.domain.repository

import kotlinx.coroutines.flow.Flow

/** Ajustes del usuario que usan los casos de uso. */
interface SettingsRepository {
    val activeSourceId: Flow<Long?>

    val audioOnlyByDefault: Flow<Boolean>

    val dataWarningShown: Flow<Boolean>

    suspend fun setActiveSourceId(id: Long?)

    suspend fun setAudioOnlyByDefault(value: Boolean)

    suspend fun setDataWarningShown(value: Boolean)
}
