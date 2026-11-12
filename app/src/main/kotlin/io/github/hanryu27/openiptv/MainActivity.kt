package io.github.hanryu27.openiptv

import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dagger.hilt.android.AndroidEntryPoint
import io.github.hanryu27.openiptv.core.domain.playback.PlaybackController
import io.github.hanryu27.openiptv.core.ui.theme.OpenIptvTheme
import io.github.hanryu27.openiptv.feature.mobile.MobileApp
import io.github.hanryu27.openiptv.feature.mobile.player.LocalInPictureInPicture
import io.github.hanryu27.openiptv.feature.mobile.player.LocalPictureInPictureHost
import io.github.hanryu27.openiptv.feature.mobile.player.PictureInPictureHost
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity :
    ComponentActivity(),
    PictureInPictureHost {
    @Inject
    lateinit var playback: PlaybackController

    private var eligibleForPip = false
    private var inPip by mutableStateOf(false)
    private var videoBounds: Rect? = null

    /** `true` desde que entramos en PiP hasta que la actividad vuelve a primer plano. */
    private var leftForPip = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CompositionLocalProvider(
                LocalPictureInPictureHost provides this,
                LocalInPictureInPicture provides inPip,
            ) {
                OpenIptvTheme { MobileApp() }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        playback.connect()
    }

    override fun onResume() {
        super.onResume()
        leftForPip = false
    }

    override fun onStop() {
        // Si se cierra la ventana flotante, la actividad se detiene sin haber vuelto a primer plano: se acaba la
        // reproducción. (`isInPictureInPictureMode` ya es falso en ese momento, por lo que no sirve de criterio.)
        if (leftForPip) playback.stop()
        leftForPip = false
        playback.disconnect()
        super.onStop()
    }

    override fun setEligible(eligible: Boolean) {
        eligibleForPip = eligible
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setPictureInPictureParams(pipParams(autoEnter = eligible))
    }

    override fun setVideoBounds(bounds: Rect?) {
        videoBounds = bounds
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && eligibleForPip) {
            setPictureInPictureParams(pipParams(autoEnter = true))
        }
    }

    override fun enter() {
        enterPictureInPictureMode(pipParams(autoEnter = false))
    }

    /** Antes de Android 12 no hay entrada automática: se entra al pulsar Inicio. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && eligibleForPip) enter()
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        if (isInPictureInPictureMode) leftForPip = true
    }

    private fun pipParams(autoEnter: Boolean): PictureInPictureParams =
        PictureInPictureParams
            .Builder()
            .setAspectRatio(Rational(PIP_WIDTH, PIP_HEIGHT))
            .setSourceRectHint(videoBounds)
            .apply { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(autoEnter) }
            .build()

    private companion object {
        const val PIP_WIDTH = 16
        const val PIP_HEIGHT = 9
    }
}
