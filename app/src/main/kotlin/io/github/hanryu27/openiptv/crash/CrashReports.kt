package io.github.hanryu27.openiptv.crash

import android.app.Application
import io.github.hanryu27.openiptv.BuildConfig
import io.github.hanryu27.openiptv.R
import org.acra.ACRA
import org.acra.ReportField
import org.acra.config.dialog
import org.acra.data.StringFormat
import org.acra.ktx.initAcra

/**
 * Informes de fallos (D46): justo después de un cierre inesperado, la app pregunta si se informa del fallo y, si el
 * usuario acepta, abre en el navegador una incidencia de GitHub con el informe ya escrito ([GitHubIssueSender]). No
 * hay servidor ni se publica nada sin que el usuario lo decida. Activo en las builds release; en debug, solo con
 * `openiptv.crashReports=true`.
 */
object CrashReports {
    fun install(app: Application) {
        if (!BuildConfig.CRASH_REPORTS) return
        app.initAcra {
            buildConfigClass = BuildConfig::class.java
            reportFormat = StringFormat.KEY_VALUE_LIST
            // Solo lo necesario para entender el fallo: nada de logcat, preferencias, ajustes ni identificadores.
            reportContent = reportFields
            dialog {
                title = app.getString(R.string.crash_dialog_title)
                text = app.getString(R.string.crash_dialog_text)
                commentPrompt = app.getString(R.string.crash_dialog_comment)
                positiveButtonText = app.getString(R.string.crash_dialog_send)
                negativeButtonText = app.getString(R.string.crash_dialog_discard)
                resTheme = android.R.style.Theme_DeviceDefault_Dialog
            }
        }
    }

    private val reportFields =
        listOf(
            ReportField.APP_VERSION_NAME,
            ReportField.APP_VERSION_CODE,
            ReportField.ANDROID_VERSION,
            ReportField.BRAND,
            ReportField.PHONE_MODEL,
            ReportField.USER_CRASH_DATE,
            ReportField.STACK_TRACE,
            ReportField.USER_COMMENT,
        )

    /** `true` en el proceso aparte en el que ACRA enseña el diálogo y envía: ahí no se arranca nada de la app. */
    fun isReporterProcess(): Boolean = ACRA.isACRASenderServiceProcess()
}
