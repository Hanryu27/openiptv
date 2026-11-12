package io.github.hanryu27.openiptv.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import io.github.hanryu27.openiptv.core.domain.repository.SettingsRepository
import io.github.hanryu27.openiptv.core.model.CinemaGroup
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultSettingsRepository
    @Inject
    constructor(
        private val store: DataStore<Preferences>,
    ) : SettingsRepository {
        /** Fuente seleccionada como filtro; `null` = todas. */
        override val activeSourceId: Flow<Long?> = store.data.map { it[ACTIVE_SOURCE] }

        override val audioOnlyByDefault: Flow<Boolean> = store.data.map { it[AUDIO_ONLY] ?: false }

        /** `true` si ya se mostró el aviso de que el modo solo audio sigue descargando el vídeo. */
        override val dataWarningShown: Flow<Boolean> = store.data.map { it[DATA_WARNING_SHOWN] ?: false }

        /** Grupos que el usuario ha marcado para verse en Cine aunque sus URLs no sean de película (D40). */
        val cinemaGroups: Flow<Set<CinemaGroup>> =
            store.data.map { prefs -> prefs[CINEMA_GROUPS].orEmpty().mapNotNull(CinemaGroup::parse).toSet() }

        suspend fun setCinemaGroup(
            group: CinemaGroup,
            shown: Boolean,
        ) {
            store.edit {
                val current = it[CINEMA_GROUPS].orEmpty()
                it[CINEMA_GROUPS] = if (shown) current + group.encoded() else current - group.encoded()
            }
        }

        override suspend fun setActiveSourceId(id: Long?) {
            store.edit { if (id == null) it.remove(ACTIVE_SOURCE) else it[ACTIVE_SOURCE] = id }
        }

        override suspend fun setAudioOnlyByDefault(value: Boolean) {
            store.edit { it[AUDIO_ONLY] = value }
        }

        /** `true` si ya se avisó en el coche de que con datos móviles también se descarga el vídeo (REQ-AUTO-05). */
        val carDataWarningShown: Flow<Boolean> = store.data.map { it[CAR_DATA_WARNING_SHOWN] ?: false }

        suspend fun setCarDataWarningShown(value: Boolean) {
            store.edit { it[CAR_DATA_WARNING_SHOWN] = value }
        }

        override suspend fun setDataWarningShown(value: Boolean) {
            store.edit { it[DATA_WARNING_SHOWN] = value }
        }

        private companion object {
            val ACTIVE_SOURCE = longPreferencesKey("active_source_id")
            val AUDIO_ONLY = booleanPreferencesKey("audio_only_by_default")
            val CINEMA_GROUPS = stringSetPreferencesKey("cinema_groups")
            val DATA_WARNING_SHOWN = booleanPreferencesKey("data_warning_shown")
            val CAR_DATA_WARNING_SHOWN = booleanPreferencesKey("car_data_warning_shown")
        }
    }
