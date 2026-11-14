package io.github.hanryu27.openiptv.crash

import android.content.Context
import org.acra.ReportField
import org.acra.config.CoreConfiguration
import org.acra.config.ReportingAdministrator
import org.acra.data.CrashReportData

/**
 * Limpia la traza con [CrashReportRedactor] antes de que ACRA guarde el informe en disco y lo ofrezca: ni el fichero
 * pendiente ni la incidencia de GitHub llevan URLs ni credenciales. ACRA lo carga por `ServiceLoader`
 * (`META-INF/services/org.acra.config.ReportingAdministrator`).
 */
class RedactingAdministrator : ReportingAdministrator {
    override fun shouldSendReport(
        context: Context,
        config: CoreConfiguration,
        crashReportData: CrashReportData,
    ): Boolean {
        if (crashReportData.containsKey(ReportField.STACK_TRACE)) {
            val trace = crashReportData.getString(ReportField.STACK_TRACE)
            crashReportData.put(ReportField.STACK_TRACE, CrashReportRedactor.redact(trace))
        }
        return true
    }
}
