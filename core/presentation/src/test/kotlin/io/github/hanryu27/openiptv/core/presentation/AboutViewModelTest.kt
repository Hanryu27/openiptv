package io.github.hanryu27.openiptv.core.presentation

import io.github.hanryu27.openiptv.core.domain.repository.AboutRepository
import io.github.hanryu27.openiptv.core.domain.usecase.GetAboutInfoUseCase
import io.github.hanryu27.openiptv.core.model.AboutInfo
import io.github.hanryu27.openiptv.core.model.OpenSourceLibrary
import io.github.hanryu27.openiptv.core.model.OpenSourceLicense
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class AboutViewModelTest {
    private val info =
        AboutInfo(
            versionName = "1.2.3",
            sourceCodeUrl = "https://example.com/openiptv",
            license = "Apache License",
            notice = "OpenIPTV notice",
            libraries =
                listOf(
                    OpenSourceLibrary(
                        "androidx.media3:media3-exoplayer",
                        "Media3",
                        "1.11.1",
                        null,
                        listOf(OpenSourceLicense("Apache", null, "x")),
                    ),
                ),
        )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the screen shows nothing until the about info is loaded, then shows it`() {
        val pending = CompletableDeferred<AboutInfo>()
        val repository =
            object : AboutRepository {
                override suspend fun about() = pending.await()
            }
        val vm = AboutViewModel(GetAboutInfoUseCase(repository))

        assertNull(vm.about.value)
        pending.complete(info)
        assertEquals(info, vm.about.value)
    }
}
