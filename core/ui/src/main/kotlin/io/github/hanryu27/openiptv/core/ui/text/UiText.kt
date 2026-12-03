package io.github.hanryu27.openiptv.core.ui.text

import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.hanryu27.openiptv.core.model.BackupError
import io.github.hanryu27.openiptv.core.model.BackupMessage
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.PlaybackFailure
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.Source
import io.github.hanryu27.openiptv.core.model.SourceFieldError
import io.github.hanryu27.openiptv.core.model.XtreamAccount
import io.github.hanryu27.openiptv.core.model.XtreamFormat
import io.github.hanryu27.openiptv.core.ui.R

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404

@Composable
fun ImportError.message(): String =
    when (this) {
        ImportError.InvalidUrl -> stringResource(R.string.import_error_invalid_url)
        ImportError.Unreachable -> stringResource(R.string.import_error_unreachable)
        ImportError.LocalNetworkDenied -> stringResource(R.string.import_error_local_network)
        is ImportError.Http ->
            when (code) {
                HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> stringResource(R.string.import_error_http_auth, code)
                HTTP_NOT_FOUND -> stringResource(R.string.import_error_http_not_found, code)
                else -> stringResource(R.string.import_error_http_other, code)
            }
        ImportError.FileUnavailable -> stringResource(R.string.import_error_file_unavailable)
        ImportError.Empty -> stringResource(R.string.import_error_empty)
        ImportError.NotPlaylist -> stringResource(R.string.import_error_not_playlist)
        ImportError.NotGuide -> stringResource(R.string.import_error_not_guide)
        ImportError.NotXtream -> stringResource(R.string.import_error_not_xtream)
        ImportError.AuthFailed -> stringResource(R.string.import_error_auth_failed)
        ImportError.PasswordMissing -> stringResource(R.string.import_error_password_missing)
        is ImportError.AccountInactive ->
            if (status.isNullOrBlank()) {
                stringResource(R.string.import_error_account_inactive)
            } else {
                stringResource(R.string.import_error_account_status, status.orEmpty())
            }
        ImportError.Unknown -> stringResource(R.string.import_error_unknown)
    }

@Composable
fun PlaybackFailure.message(): String =
    stringResource(
        when (this) {
            PlaybackFailure.NETWORK -> R.string.player_error_network
            PlaybackFailure.LOCAL_NETWORK -> R.string.player_error_local_network
            PlaybackFailure.FORBIDDEN -> R.string.player_error_forbidden
            PlaybackFailure.NOT_FOUND -> R.string.player_error_not_found
            PlaybackFailure.NO_STREAM -> R.string.player_error_no_stream
            PlaybackFailure.UNSUPPORTED_FORMAT -> R.string.player_error_unsupported
            PlaybackFailure.UNKNOWN -> R.string.player_error_unknown
        },
    )

@Composable
fun RefreshInterval.label(): String =
    stringResource(
        when (this) {
            RefreshInterval.OFF -> R.string.editor_interval_off
            RefreshInterval.HOURS_6 -> R.string.editor_interval_6
            RefreshInterval.HOURS_12 -> R.string.editor_interval_12
            RefreshInterval.HOURS_24 -> R.string.editor_interval_24
        },
    )

@Composable
fun SourceFieldError.message(): String =
    stringResource(
        when (this) {
            SourceFieldError.NAME_REQUIRED -> R.string.editor_error_name
            SourceFieldError.URL_REQUIRED -> R.string.editor_error_url_required
            SourceFieldError.URL_INVALID -> R.string.editor_error_url_invalid
            SourceFieldError.FILE_REQUIRED -> R.string.editor_error_file_required
            SourceFieldError.USERNAME_REQUIRED -> R.string.editor_error_username
            SourceFieldError.PASSWORD_REQUIRED -> R.string.editor_error_password
        },
    )

/** «Cuenta activa · caduca el 3 mar 2027 · 2 conexiones» (REQ-SRC-07). */
@Composable
fun XtreamAccount.summary(): String {
    val status =
        if (isActive) {
            stringResource(R.string.sources_account_active)
        } else {
            stringResource(R.string.sources_account_inactive, status.orEmpty())
        }
    val expiry =
        expiresAt?.let {
            val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR
            stringResource(R.string.sources_account_expires, DateUtils.formatDateTime(LocalContext.current, it, flags))
        } ?: stringResource(R.string.sources_account_no_expiry)
    val connections = maxConnections?.let { pluralStringResource(R.plurals.sources_account_connections, it, it) }
    return listOfNotNull(status, expiry, connections).joinToString(" \u00b7 ")
}

/** Estado de la guía de una fuente: importando, con error, la fecha de la última importación o pendiente. */
@Composable
fun Source.guideStatus(busy: Boolean): String {
    val error = epgError
    val refreshedAt = epgRefreshedAt
    return when {
        busy -> stringResource(R.string.sources_guide_importing)
        error != null -> stringResource(R.string.sources_guide_failed, error.message())
        refreshedAt != null -> stringResource(R.string.sources_guide_updated, relativeTime(refreshedAt))
        else -> stringResource(R.string.sources_guide_pending)
    }
}

/** «hace 5 minutos». */
fun relativeTime(millis: Long): String =
    DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

@Composable
fun XtreamFormat.label(): String =
    stringResource(if (this == XtreamFormat.M3U8) R.string.editor_format_m3u8 else R.string.editor_format_ts)

/** Texto del resultado de una copia de seguridad (REQ-NF-06). */
@Composable
fun BackupMessage.text(): String =
    when (this) {
        BackupMessage.Exported -> stringResource(R.string.backup_exported)
        is BackupMessage.Imported -> {
            val result = summary
            val base =
                stringResource(
                    R.string.backup_imported,
                    result.sourcesAdded,
                    result.sourcesAlreadyThere,
                    result.favoritesAdded,
                )
            // Solo se descargan las fuentes nuevas con lo necesario: las cuentas Xtream llegan sin contraseña (D30).
            val downloading = result.sourcesAdded > result.accountsNeedingPassword
            listOfNotNull(
                base,
                stringResource(R.string.backup_imported_downloading).takeIf { downloading },
                stringResource(R.string.backup_imported_passwords).takeIf { result.accountsNeedingPassword > 0 },
            ).joinToString("\n")
        }
        is BackupMessage.Failed ->
            when (error) {
                BackupError.NOT_A_BACKUP -> stringResource(R.string.backup_error_not_a_backup)
                BackupError.UNSUPPORTED_VERSION -> stringResource(R.string.backup_error_version)
                null -> stringResource(R.string.backup_error_io)
            }
    }
