package io.github.hanryu27.openiptv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dagger.hilt.android.AndroidEntryPoint
import io.github.hanryu27.openiptv.core.domain.playback.PlaybackController
import io.github.hanryu27.openiptv.feature.tv.TvApp
import io.github.hanryu27.openiptv.feature.tv.TvTheme
import javax.inject.Inject

@AndroidEntryPoint
class TvActivity : ComponentActivity() {
    @Inject
    lateinit var playback: PlaybackController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TvTheme { TvApp() }
        }
    }

    override fun onStart() {
        super.onStart()
        playback.connect()
    }

    override fun onStop() {
        playback.disconnect()
        super.onStop()
    }
}
