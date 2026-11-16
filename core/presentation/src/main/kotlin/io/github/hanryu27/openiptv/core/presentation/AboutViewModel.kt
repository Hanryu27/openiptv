package io.github.hanryu27.openiptv.core.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.hanryu27.openiptv.core.domain.usecase.GetAboutInfoUseCase
import io.github.hanryu27.openiptv.core.model.AboutInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Pantalla «Acerca de» del móvil y la TV: carga una vez la versión, la licencia y las librerías. */
@HiltViewModel
class AboutViewModel
    @Inject
    constructor(
        getAboutInfo: GetAboutInfoUseCase,
    ) : ViewModel() {
        private val _about = MutableStateFlow<AboutInfo?>(null)

        /** `null` mientras carga. */
        val about: StateFlow<AboutInfo?> = _about.asStateFlow()

        init {
            viewModelScope.launch { _about.value = getAboutInfo() }
        }
    }
