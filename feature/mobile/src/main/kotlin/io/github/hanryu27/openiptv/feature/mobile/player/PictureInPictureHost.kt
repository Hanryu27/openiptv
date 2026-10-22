package io.github.hanryu27.openiptv.feature.mobile.player

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf

/** Lo que el reproductor necesita de la actividad para entrar en imagen en imagen (REQ-PLAY-04). */
interface PictureInPictureHost {
    /** Indica si ahora mismo conviene pasar a PiP al salir de la app (hay vídeo reproduciéndose). */
    fun setEligible(eligible: Boolean)

    /** Posición del vídeo en la ventana: la transición a PiP parte de ahí. */
    fun setVideoBounds(bounds: android.graphics.Rect?)

    /** Entra en PiP ya. */
    fun enter()
}

val LocalPictureInPictureHost = staticCompositionLocalOf<PictureInPictureHost?> { null }

/** `true` mientras la actividad se muestra en la ventana flotante de PiP. */
val LocalInPictureInPicture = compositionLocalOf { false }
