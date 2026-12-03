package io.github.hanryu27.openiptv.core.playback

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.UnrecognizedInputFormatException
import io.github.hanryu27.openiptv.core.model.LocalNetworkDeniedException
import io.github.hanryu27.openiptv.core.model.PlaybackFailure

/** Traduce un [PlaybackException] a uno de los motivos que la UI sabe explicar (REQ-PLAY-07). */
object FailureClassifier {
    private const val HTTP_UNAUTHORIZED = 401
    private const val HTTP_FORBIDDEN = 403
    private const val HTTP_NOT_FOUND = 404
    private const val HTTP_GONE = 410

    fun classify(error: PlaybackException): PlaybackFailure =
        when {
            error.hasCause<LocalNetworkDeniedException>() -> PlaybackFailure.LOCAL_NETWORK
            // Ningún extractor reconoce lo recibido: el servidor no manda vídeo (p. ej. un 200 sin datos), no es que
            // el dispositivo no sepa reproducirlo.
            error.hasCause<UnrecognizedInputFormatException>() -> PlaybackFailure.NO_STREAM
            else -> classifyCode(error)
        }

    private fun classifyCode(error: PlaybackException): PlaybackFailure =
        when (error.errorCode) {
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
            PlaybackException.ERROR_CODE_IO_CLEARTEXT_NOT_PERMITTED,
            // Una conexión que se corta a mitad de stream (lectura, no apertura) llega como IO sin especificar.
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_TIMEOUT,
            -> PlaybackFailure.NETWORK

            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> classifyHttp(httpStatus(error))

            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND -> PlaybackFailure.NOT_FOUND

            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FAILED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            -> PlaybackFailure.UNSUPPORTED_FORMAT

            else -> PlaybackFailure.UNKNOWN
        }

    /** Solo los fallos de red merecen reintento: un 403 o un formato no soportado no se arreglan esperando. */
    fun isRetryable(failure: PlaybackFailure): Boolean = failure == PlaybackFailure.NETWORK

    private fun classifyHttp(status: Int?): PlaybackFailure =
        when (status) {
            HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> PlaybackFailure.FORBIDDEN
            HTTP_NOT_FOUND, HTTP_GONE -> PlaybackFailure.NOT_FOUND
            else -> PlaybackFailure.NETWORK
        }

    private inline fun <reified T : Throwable> Throwable.hasCause(): Boolean =
        generateSequence(this as Throwable?) { it.cause }.any { it is T }

    private fun httpStatus(error: Throwable): Int? {
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) return cause.responseCode
            cause = cause.cause
        }
        return null
    }
}
