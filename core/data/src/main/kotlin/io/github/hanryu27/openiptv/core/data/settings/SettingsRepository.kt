package io.github.hanryu27.openiptv.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SettingsRepository
    @Inject
    constructor(
        private val store: DataStore<Preferences>,
    ) {
        /** Fuente seleccionada como filtro; `null` = todas. */
        val activeSourceId: Flow<Long?> = store.data.map { it[ACTIVE_SOURCE] }

        val audioOnlyByDefault: Flow<Boolean> = store.data.map { it[AUDIO_ONLY] ?: false }

        /** `true` si ya se mostró el aviso de que el modo solo audio sigue descargando el vídeo. */
        val dataWarningShown: Flow<Boolean> = store.data.map { it[DATA_WARNING_SHOWN] ?: false }

        suspend fun setActiveSourceId(id: Long?) {
            store.edit { if (id == null) it.remove(ACTIVE_SOURCE) else it[ACTIVE_SOURCE] = id }
        }

        suspend fun setAudioOnlyByDefault(value: Boolean) {
            store.edit { it[AUDIO_ONLY] = value }
        }

        suspend fun setDataWarningShown(value: Boolean) {
            store.edit { it[DATA_WARNING_SHOWN] = value }
        }

        private companion object {
            val ACTIVE_SOURCE = longPreferencesKey("active_source_id")
            val AUDIO_ONLY = booleanPreferencesKey("audio_only_by_default")
            val DATA_WARNING_SHOWN = booleanPreferencesKey("data_warning_shown")
        }
    }
