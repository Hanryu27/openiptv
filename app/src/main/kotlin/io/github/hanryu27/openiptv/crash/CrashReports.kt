package io.github.hanryu27.openiptv.crash

import android.app.Application
import io.github.hanryu27.openiptv.BuildConfig
import io.github.hanryu27.openiptv.R
import org.acra.ACRA
import org.acra.ReportField
import org.acra.config.dialog
import org.acra.config.mailSender
import org.acra.data.StringFormat
import org.acra.ktx.initAcra

/**
 * Informes de fallos (D46): tras un cierre inesperado, la próxima vez la app pregunta si se envía el informe y, si
 * el usuario acepta, abre su app de correo con el texto ya escrito. No hay servidor ni se envía nada sin preguntar.
 * Solo se activa si la build lleva una dirección (`openiptv.crashReportEmail`).
 */
object CrashReports {
    fun install(app: Application) {
        val mailTo = BuildConfig.CRASH_REPORT_EMAIL
        if (mailTo.isBlank()) return
        app.initAcra {
            buildConfigClass = BuildConfig::class.java
            reportFormat = StringFormat.KEY_VALUE_LIST
            // Solo lo necesario para entender el fallo: nada de logcat, preferencias, ajustes ni identificadores.
            reportContent = reportFields
            mailSender {
                this.mailTo = mailTo
                reportAsFile = false
                subject = app.getString(R.string.crash_mail_subject, BuildConfig.VERSION_NAME)
            }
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
