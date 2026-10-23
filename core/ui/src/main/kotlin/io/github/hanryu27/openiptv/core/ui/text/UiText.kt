package io.github.hanryu27.openiptv.core.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.hanryu27.openiptv.core.model.ImportError
import io.github.hanryu27.openiptv.core.model.PlaybackFailure
import io.github.hanryu27.openiptv.core.model.RefreshInterval
import io.github.hanryu27.openiptv.core.model.SourceFieldError
import io.github.hanryu27.openiptv.core.ui.R

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404

@Composable
fun ImportError.message(): String =
    when (this) {
        ImportError.InvalidUrl -> stringResource(R.string.import_error_invalid_url)
        ImportError.Unreachable -> stringResource(R.string.import_error_unreachable)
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
            PlaybackFailure.FORBIDDEN -> R.string.player_error_forbidden
            PlaybackFailure.NOT_FOUND -> R.string.player_error_not_found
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
