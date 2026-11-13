package io.github.hanryu27.openiptv.crash

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import org.acra.ReportField
import org.acra.config.CoreConfiguration
import org.acra.data.CrashReportData
import org.acra.sender.ReportSender
import org.acra.sender.ReportSenderFactory

/**
 * Abre en el navegador una incidencia nueva de GitHub con el informe (D46). No envía nada por sí mismo: el usuario
 * decide en GitHub si la publica. La traza ya llega limpia ([RedactingAdministrator]); el comentario se limpia aquí.
 */
class GitHubIssueSender : ReportSender {
    override fun send(
        context: Context,
        errorContent: CrashReportData,
    ) {
        fun field(field: ReportField) = errorContent.getString(field).orEmpty()
        val report =
            GitHubIssueReport.Report(
                versionName = field(ReportField.APP_VERSION_NAME),
                versionCode = field(ReportField.APP_VERSION_CODE),
                androidVersion = field(ReportField.ANDROID_VERSION),
                brand = field(ReportField.BRAND),
                model = field(ReportField.PHONE_MODEL),
                date = field(ReportField.USER_CRASH_DATE),
                stackTrace = field(ReportField.STACK_TRACE),
                comment = CrashReportRedactor.redact(field(ReportField.USER_COMMENT)),
            )
        val intent =
            Intent(Intent.ACTION_VIEW, GitHubIssueReport.url(report).toUri())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // Sin navegador no hay dónde abrirlo; el informe se descarta igual que con «No enviar».
            Log.w(TAG, "No browser to open the crash report")
        }
    }

    /** Abre una actividad: ACRA debe llamarlo con la app aún en primer plano. */
    override fun requiresForeground(): Boolean = true

    private companion object {
        const val TAG = "CrashReports"
    }
}

/** ACRA lo carga por `ServiceLoader` (`META-INF/services/org.acra.sender.ReportSenderFactory`). */
class GitHubIssueSenderFactory : ReportSenderFactory {
    override fun create(
        context: Context,
        config: CoreConfiguration,
    ): ReportSender = GitHubIssueSender()
}
