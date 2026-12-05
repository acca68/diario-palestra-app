package tech.mmarca.openvitals.features.reports

import android.content.Context
import java.time.LocalDate
import javax.inject.Inject
import tech.mmarca.openvitals.R
import tech.mmarca.openvitals.domain.model.ReportMedicalSection
import tech.mmarca.openvitals.features.reports.pdf.ReportPdfMedicalLabels

/**
 * The report's medical section. Diario Palestra removed the medical records area, so the
 * report never offers it: nothing is available and nothing is loaded.
 */
class ReportMedicalLoader @Inject constructor() {
    fun isAvailable(): Boolean = false

    @Suppress("UNUSED_PARAMETER", "RedundantSuspendModifier")
    suspend fun load(start: LocalDate, end: LocalDate): ReportMedicalSection? = null
}

internal fun medicalLabels(context: Context): ReportPdfMedicalLabels = ReportPdfMedicalLabels(
    title = context.getString(R.string.medical_records_title),
    scope = "",
    categoryTitles = emptyMap(),
    date = "",
    status = "",
    value = "",
    source = "",
    noneRecorded = { it },
    noneInRange = { it },
    ownOnly = { it },
    leftOut = { it },
    failed = { it },
    disclaimer = "",
    statusLabel = { it },
    dateLabel = { it },
)
