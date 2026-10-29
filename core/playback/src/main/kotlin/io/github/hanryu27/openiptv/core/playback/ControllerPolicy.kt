package io.github.hanryu27.openiptv.core.playback

/**
 * Quién puede conectarse al servicio de reproducción, que está exportado para Android Auto (REQ-AUTO-01).
 * Se acepta a la propia app y a los controladores de confianza del sistema (`ControllerInfo.isTrusted`: apps de
 * sistema o con permiso de control multimedia, como la notificación o Android Auto). Cualquier otra app se rechaza,
 * así que no puede navegar por las listas ni reproducir.
 */
object ControllerPolicy {
    /** Paquetes de Android Auto (en el móvil y en el Desktop Head Unit) y de Android Automotive. */
    private val CAR_PACKAGES =
        setOf(
            "com.google.android.projection.gearhead",
            "com.android.car.media",
            "com.google.android.carassistant",
        )

    fun accepts(
        controllerPackage: String,
        ownPackage: String,
        isTrusted: Boolean,
    ): Boolean = controllerPackage == ownPackage || isTrusted

    /** `true` si quien controla es el coche: entonces no se dibuja vídeo (REQ-AUTO-03). */
    fun isCar(controllerPackage: String): Boolean = controllerPackage in CAR_PACKAGES
}
