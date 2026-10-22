package io.github.hanryu27.openiptv.core.domain.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.GetSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SaveSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.SourceFieldError
import io.github.hanryu27.openiptv.core.domain.usecase.SourceValidation
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.SourceDraft
import io.github.hanryu27.openiptv.core.model.SourceType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SourceEditorState(
    val initialised: Boolean = false,
    val sourceId: Long? = null,
    val type: SourceType = SourceType.M3U_URL,
    val name: String = "",
    /** URL, o URI del documento si es un fichero. */
    val location: String = "",
    /** Nombre legible del fichero elegido. */
    val fileLabel: String = "",
    val userAgent: String = "",
    val referer: String = "",
    val interval: RefreshInterval = RefreshInterval.OFF,
    val errors: Map<SourceValidation.Field, SourceFieldError> = emptyMap(),
    val saving: Boolean = false,
    /** Fallo de la última importación; la fuente ya está guardada y se puede corregir. */
    val importError: ImportError? = null,
    val done: Boolean = false,
)

@HiltViewModel
class SourceEditorViewModel
    @Inject
    constructor(
        private val getSource: GetSourceUseCase,
        private val saveSource: SaveSourceUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow(SourceEditorState())
        val state: StateFlow<SourceEditorState> = _state.asStateFlow()

        /** Carga la fuente [sourceId] para editarla o prepara una nueva de tipo [type]. Solo actúa la primera vez. */
        fun start(
            sourceId: Long?,
            type: SourceType,
        ) {
            if (_state.value.initialised) return
            _state.update { it.copy(initialised = true, sourceId = sourceId, type = type) }
            if (sourceId == null) return
            viewModelScope.launch {
                val source = getSource(sourceId) ?: return@launch
                _state.update {
                    it.copy(
                        type = source.type,
                        name = source.name,
                        location = source.location,
                        fileLabel = source.name,
                        userAgent = source.userAgent.orEmpty(),
                        referer = source.referer.orEmpty(),
                        interval = source.refreshInterval,
                    )
                }
            }
        }

        fun onName(value: String) = edit { copy(name = value, errors = errors - SourceValidation.Field.NAME) }

        fun onLocation(value: String) =
            edit { copy(location = value, errors = errors - SourceValidation.Field.LOCATION) }

        fun onFileChosen(
            uri: String,
            label: String,
        ) = edit {
            copy(
                location = uri,
                fileLabel = label,
                name = name.ifBlank { label.substringBeforeLast('.') },
                errors = errors - SourceValidation.Field.LOCATION,
            )
        }

        fun onUserAgent(value: String) = edit { copy(userAgent = value) }

        fun onReferer(value: String) = edit { copy(referer = value) }

        fun onInterval(value: RefreshInterval) = edit { copy(interval = value) }

        fun save() {
            val current = _state.value
            if (current.saving) return
            val errors = SourceValidation.validate(current.type, current.name, current.location)
            if (errors.isNotEmpty()) {
                _state.update { it.copy(errors = errors) }
                return
            }
            _state.update { it.copy(saving = true, importError = null) }
            viewModelScope.launch {
                val result = saveSource(current.sourceId, current.toDraft())
                _state.update {
                    it.copy(
                        saving = false,
                        sourceId = result.sourceId,
                        importError = result.importError,
                        done = result.importError == null,
                    )
                }
            }
        }

        private fun edit(block: SourceEditorState.() -> SourceEditorState) = _state.update { it.block() }

        private fun SourceEditorState.toDraft() =
            SourceDraft(
                type = type,
                name = name.trim(),
                location = location.trim(),
                userAgent = userAgent.trim().ifEmpty { null },
                referer = referer.trim().ifEmpty { null },
                refreshInterval = interval,
            )
    }
