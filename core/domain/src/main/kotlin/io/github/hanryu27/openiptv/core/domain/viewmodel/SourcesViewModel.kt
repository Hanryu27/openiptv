package io.github.hanryu27.openiptv.core.domain.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.DeleteSourceUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ExportBackupUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ImportBackupUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveGuideBusyUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.ObserveSourcesUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.RefreshGuideUseCase
import io.github.hanryu27.openiptv.core.domain.usecase.RefreshSourceUseCase
import io.github.hanryu27.openiptv.core.model.BackupException
import io.github.hanryu27.openiptv.core.model.BackupMessage
import io.github.hanryu27.openiptv.core.model.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

data class SourcesUiState(
    val loaded: Boolean = false,
    val sources: List<Source> = emptyList(),
    /** Fuentes que se están descargando ahora mismo. */
    val refreshing: Set<Long> = emptySet(),
    /** Fuentes cuya guía se está importando en segundo plano. */
    val guideBusy: Set<Long> = emptySet(),
    /** Resultado de la última copia de seguridad, hasta que la pantalla lo descarte. */
    val backupMessage: BackupMessage? = null,
    /** `true` mientras se exporta o se importa una copia. */
    val backupBusy: Boolean = false,
)

@HiltViewModel
class SourcesViewModel
    @Inject
    constructor(
        observeSources: ObserveSourcesUseCase,
        observeGuideBusy: ObserveGuideBusyUseCase,
        private val refreshSource: RefreshSourceUseCase,
        private val refreshGuide: RefreshGuideUseCase,
        private val exportBackup: ExportBackupUseCase,
        private val importBackup: ImportBackupUseCase,
        private val deleteSource: DeleteSourceUseCase,
    ) : ViewModel() {
        private val refreshing = MutableStateFlow<Set<Long>>(emptySet())
        private val backup = MutableStateFlow<Pair<BackupMessage?, Boolean>>(null to false)

        val state: StateFlow<SourcesUiState> =
            combine(
                observeSources(),
                refreshing,
                observeGuideBusy(),
                backup,
            ) { sources, busy, guides, (message, working) ->
                SourcesUiState(
                    loaded = true,
                    sources = sources,
                    refreshing = busy,
                    guideBusy = guides,
                    backupMessage = message,
                    backupBusy = working,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SourcesUiState())

        /** El resultado (fecha o error) queda anotado en la propia fuente, que la pantalla ya observa. */
        fun refresh(id: Long) {
            if (id in refreshing.value) return
            refreshing.update { it + id }
            viewModelScope.launch {
                try {
                    refreshSource(id)
                } finally {
                    refreshing.update { it - id }
                }
            }
        }

        /** Importa de nuevo la guía de la fuente, sin tocar su lista de canales. */
        fun refreshGuide(id: Long) {
            viewModelScope.launch { refreshGuide.invoke(id) }
        }

        /** Escribe una copia en el destino que devuelva [open] (un fichero elegido por el usuario). */
        fun exportBackup(open: () -> OutputStream?) =
            runBackup {
                val out = open() ?: return@runBackup BackupMessage.Failed(null)
                out.use { exportBackup(it) }
                BackupMessage.Exported
            }

        /** Lee una copia del fichero que devuelva [open], la añade a lo que hay y descarga las listas nuevas. */
        fun importBackup(open: () -> InputStream?) =
            runBackup {
                val input = open() ?: return@runBackup BackupMessage.Failed(null)
                BackupMessage.Imported(input.use { importBackup(it) })
            }

        fun dismissBackupMessage() {
            backup.update { null to it.second }
        }

        @Suppress("SwallowedException") // El usuario recibe un mensaje; los detalles de E/S no le sirven.
        private fun runBackup(block: suspend () -> BackupMessage) {
            if (backup.value.second) return
            backup.value = null to true
            viewModelScope.launch {
                val message =
                    try {
                        withContext(Dispatchers.IO) { block() }
                    } catch (e: BackupException) {
                        BackupMessage.Failed(e.error)
                    } catch (e: IOException) {
                        BackupMessage.Failed(null)
                    }
                backup.value = message to false
            }
        }

        fun refreshAll() = state.value.sources.forEach { refresh(it.id) }

        fun delete(id: Long) {
            viewModelScope.launch { deleteSource(id) }
        }
    }

internal const val STOP_TIMEOUT_MS = 5_000L
