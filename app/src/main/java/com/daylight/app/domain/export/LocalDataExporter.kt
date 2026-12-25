package com.daylight.app.domain.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.PersonalNoteDao
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.system.usage.PackageMetadataResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

data class ExportSnapshot(
    val exportedAtMillis: Long,
    val zoneId: ZoneId,
    val sleepSessions: List<SleepSessionEntity>,
    val dailyUsages: List<DailyUsageEntity>,
    val appUsages: List<Pair<AppUsageEntity, String>>,
    val notes: List<PersonalNoteEntity>,
)

data class PdfReportLine(
    val text: String,
    val style: PdfLineStyle = PdfLineStyle.BODY,
    val extraGapPx: Float = 0f,
)

enum class PdfLineStyle { TITLE, SECTION, BODY }

@Singleton
class LocalDataExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sleepSessionDao: SleepSessionDao,
    private val dailyUsageDao: DailyUsageDao,
    private val appUsageDao: AppUsageDao,
    private val personalNoteDao: PersonalNoteDao,
    private val packageMetadataResolver: PackageMetadataResolver,
    private val timeProvider: TimeProvider,
) {
    suspend fun collectSnapshot(): ExportSnapshot = withContext(Dispatchers.IO) {
        val sleep = sleepSessionDao.observeAllActive().first()
        val daily = dailyUsageDao.observeAll().first()
        val apps = appUsageDao.observeAll().first().map { entity ->
            entity to packageMetadataResolver.resolve(entity.packageName).displayName
        }
        val notes = personalNoteDao.observeAll().first()
        ExportSnapshot(
            exportedAtMillis = timeProvider.nowMillis(),
            zoneId = timeProvider.zoneId(),
            sleepSessions = sleep,
            dailyUsages = daily,
            appUsages = apps,
            notes = notes,
        )
    }

    suspend fun exportCsvToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = collectSnapshot()
            val csv = buildCsvContent(snapshot)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open destination file stream")
            snapshot.sleepSessions.size + snapshot.dailyUsages.size + snapshot.notes.size
        }
    }

    suspend fun exportPdfToUri(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = collectSnapshot()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                writePdfDocument(snapshot, out)
                out.flush()
            } ?: error("Unable to open destination file stream")
            snapshot.sleepSessions.size + snapshot.dailyUsages.size + snapshot.notes.size
        }
    }

    fun buildCsvContent(snapshot: ExportSnapshot): String {
        val sb = StringBuilder()
        sb.appendLine("# Daylight Offline Personal Export")
        sb.appendLine("# Exported At,${csvCell(DaylightFormatters.formatTimestamp(snapshot.exportedAtMillis, snapshot.zoneId))}")
        sb.appendLine("# Note: Sleep windows are estimated from phone inactivity and are not medical sleep.")
        sb.appendLine()

        sb.appendLine("SECTION,RECORD_TYPE,DATE_OR_WAKE_DATE,PRIMARY_VALUE,SECONDARY_VALUE,DETAIL_1,DETAIL_2,DETAIL_3")
        for (s in snapshot.sleepSessions) {
            val batteryNote = DaylightFormatters.formatSleepBatterySummary(
                s.batteryLevelStart,
                s.batteryLevelEnd,
                s.durationMinutes,
            )?.primaryText
            val detail3 = listOfNotNull(
                "${s.dataCompleteness}; interruptions=${s.interruptionMinutes}m",
                batteryNote?.let { "battery=$it" },
            ).joinToString("; ")
            sb.appendLine(
                listOf(
                    "SLEEP",
                    s.sessionType,
                    s.wakeDate,
                    DaylightFormatters.formatDuration(s.durationMinutes),
                    "Confidence ${s.confidenceScore}/100",
                    DaylightFormatters.formatTimestamp(s.startTime, snapshot.zoneId),
                    DaylightFormatters.formatTimestamp(s.endTime, snapshot.zoneId),
                    detail3,
                ).joinToString(",") { csvCell(it) },
            )
        }
        for (d in snapshot.dailyUsages) {
            sb.appendLine(
                listOf(
                    "DAILY_USAGE",
                    "SCREEN_ON",
                    d.date,
                    DaylightFormatters.formatDuration(d.screenOnMinutes),
                    "Phone-free ${DaylightFormatters.formatDuration(d.phoneFreeMinutes)}",
                    d.firstInteraction?.let { DaylightFormatters.formatTimestamp(it, snapshot.zoneId) } ?: "N/A",
                    d.lastInteraction?.let { DaylightFormatters.formatTimestamp(it, snapshot.zoneId) } ?: "N/A",
                    d.dataCompleteness,
                ).joinToString(",") { csvCell(it) },
            )
        }
        for ((app, label) in snapshot.appUsages) {
            sb.appendLine(
                listOf(
                    "APP_USAGE",
                    app.packageName,
                    app.date,
                    DaylightFormatters.formatDuration(app.foregroundMinutes),
                    label,
                    "",
                    "",
                    "",
                ).joinToString(",") { csvCell(it) },
            )
        }
        for (n in snapshot.notes) {
            sb.appendLine(
                listOf(
                    "NOTE",
                    if (n.sleepSessionId != null) "SLEEP_LINKED" else "GENERAL",
                    n.date,
                    n.title,
                    n.content,
                    DaylightFormatters.formatTimestamp(n.updatedAt, snapshot.zoneId),
                    "",
                    "",
                ).joinToString(",") { csvCell(it) },
            )
        }
        return sb.toString()
    }

    fun buildPdfReportLines(snapshot: ExportSnapshot): List<PdfReportLine> {
        val lines = mutableListOf<PdfReportLine>()
        lines += PdfReportLine("Daylight — Offline Personal Report", PdfLineStyle.TITLE, 4f)
        lines += PdfReportLine(
            "Exported locally: ${DaylightFormatters.formatTimestamp(snapshot.exportedAtMillis, snapshot.zoneId)}",
        )
        wrapPdfText(
            "Disclaimer: Sleep windows are estimates from phone inactivity, not medical diagnoses.",
        ).forEachIndexed { idx, chunk ->
            lines += PdfReportLine(
                text = chunk,
                extraGapPx = if (idx == 0) 0f else 10f,
            )
        }
        if (lines.lastOrNull()?.extraGapPx == 0f) {
            val last = lines.removeAt(lines.lastIndex)
            lines += last.copy(extraGapPx = 10f)
        }

        lines += PdfReportLine("Estimated Sleep Sessions (${snapshot.sleepSessions.size})", PdfLineStyle.SECTION, 4f)
        if (snapshot.sleepSessions.isEmpty()) {
            lines += PdfReportLine("No estimated sleep sessions stored.")
        } else {
            snapshot.sleepSessions.take(MAX_PDF_SECTION_ROWS).forEach { s ->
                val batteryNote = DaylightFormatters.formatSleepBatterySummary(
                    s.batteryLevelStart,
                    s.batteryLevelEnd,
                    s.durationMinutes,
                )?.primaryText?.let { " | Battery $it" }.orEmpty()
                appendWrappedBody(
                    lines,
                    "${s.wakeDate} | ${s.sessionType} | ${DaylightFormatters.formatDuration(s.durationMinutes)} | Conf ${s.confidenceScore}/100 | ${s.dataCompleteness}$batteryNote",
                )
            }
            if (snapshot.sleepSessions.size > MAX_PDF_SECTION_ROWS) {
                lines += PdfReportLine(
                    "Showing latest $MAX_PDF_SECTION_ROWS of ${snapshot.sleepSessions.size} sessions; export CSV for the full archive.",
                    extraGapPx = 4f,
                )
            }
        }

        lines += PdfReportLine("Daily Screen Time (${snapshot.dailyUsages.size})", PdfLineStyle.SECTION, 4f)
        if (snapshot.dailyUsages.isEmpty()) {
            lines += PdfReportLine("No daily usage summaries stored.")
        } else {
            snapshot.dailyUsages.take(MAX_PDF_SECTION_ROWS).forEach { d ->
                appendWrappedBody(
                    lines,
                    "${d.date} | Screen: ${DaylightFormatters.formatDuration(d.screenOnMinutes)} | Break: ${DaylightFormatters.formatDuration(d.phoneFreeMinutes)} | ${d.dataCompleteness}",
                )
            }
            if (snapshot.dailyUsages.size > MAX_PDF_SECTION_ROWS) {
                lines += PdfReportLine(
                    "Showing latest $MAX_PDF_SECTION_ROWS of ${snapshot.dailyUsages.size} daily summaries; export CSV for the full archive.",
                    extraGapPx = 4f,
                )
            }
        }

        lines += PdfReportLine("Top App Usage Entries (${snapshot.appUsages.size})", PdfLineStyle.SECTION, 4f)
        if (snapshot.appUsages.isEmpty()) {
            lines += PdfReportLine("No application usage records stored.")
        } else {
            snapshot.appUsages.take(MAX_PDF_SECTION_ROWS).forEach { (app, name) ->
                appendWrappedBody(
                    lines,
                    "${app.date} | $name (${app.packageName}): ${DaylightFormatters.formatDuration(app.foregroundMinutes)}",
                )
            }
            if (snapshot.appUsages.size > MAX_PDF_SECTION_ROWS) {
                lines += PdfReportLine(
                    "Showing top $MAX_PDF_SECTION_ROWS of ${snapshot.appUsages.size} app entries; export CSV for the full archive.",
                    extraGapPx = 4f,
                )
            }
        }

        lines += PdfReportLine("Personal Notes (${snapshot.notes.size})", PdfLineStyle.SECTION, 4f)
        if (snapshot.notes.isEmpty()) {
            lines += PdfReportLine("No personal notes stored.")
        } else {
            snapshot.notes.take(MAX_PDF_SECTION_ROWS).forEach { n ->
                val prefix = if (n.title.isNotBlank()) "${n.date} | ${n.title}: " else "${n.date} | "
                appendWrappedBody(lines, prefix + n.content, extraGapAfter = 3f)
            }
            if (snapshot.notes.size > MAX_PDF_SECTION_ROWS) {
                lines += PdfReportLine(
                    "Showing latest $MAX_PDF_SECTION_ROWS of ${snapshot.notes.size} notes; export CSV for the full archive.",
                    extraGapPx = 4f,
                )
            }
        }
        return lines
    }

    fun writePdfDocument(snapshot: ExportSnapshot, outputStream: OutputStream) {
        val lines = buildPdfReportLines(snapshot)
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        val lineHeight = 16f

        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.rgb(20, 90, 90)
            textSize = 13f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isAntiAlias = true
        }

        var pageNumber = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = margin + 12f

        for (line in lines) {
            if (line.style == PdfLineStyle.SECTION && y > margin + 20f) {
                y += 8f
            }
            if (y + lineHeight + line.extraGapPx > pageHeight - margin) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = margin + 12f
            }
            val paint = when (line.style) {
                PdfLineStyle.TITLE -> titlePaint
                PdfLineStyle.SECTION -> sectionPaint
                PdfLineStyle.BODY -> bodyPaint
            }
            canvas.drawText(line.text, margin, y, paint)
            y += lineHeight + line.extraGapPx
        }

        document.finishPage(page)
        try {
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun appendWrappedBody(
        target: MutableList<PdfReportLine>,
        text: String,
        extraGapAfter: Float = 0f,
    ) {
        val wrapped = wrapPdfText(text)
        wrapped.forEachIndexed { idx, chunk ->
            val gap = if (idx == wrapped.lastIndex) extraGapAfter else 0f
            target += PdfReportLine(text = chunk, extraGapPx = gap)
        }
    }

    internal fun wrapPdfText(text: String, maxCharsPerLine: Int = MAX_PDF_LINE_CHARS): List<String> {
        val paragraphs = text.replace("\r\n", "\n").replace("\r", "\n").split('\n')
        val result = mutableListOf<String>()
        for (paragraph in paragraphs) {
            val trimmed = paragraph.trim()
            if (trimmed.isEmpty()) continue
            var remaining = trimmed
            while (remaining.length > maxCharsPerLine) {
                val breakIndex = remaining.lastIndexOf(' ', startIndex = maxCharsPerLine)
                if (breakIndex > 0) {
                    result += remaining.substring(0, breakIndex).trimEnd()
                    remaining = remaining.substring(breakIndex + 1).trimStart()
                } else {
                    result += remaining.substring(0, maxCharsPerLine)
                    remaining = remaining.substring(maxCharsPerLine)
                }
            }
            if (remaining.isNotEmpty()) {
                result += remaining
            }
        }
        return if (result.isEmpty()) listOf("") else result
    }

    private fun csvCell(raw: String): String {
        val normalized = raw.replace("\r", " ").replace("\n", " ")
        val leadingTrimmed = normalized.trimStart { it == ' ' || it == '\t' }
        val needsFormulaEscape =
            normalized.startsWith("\t") ||
                (leadingTrimmed.isNotEmpty() && leadingTrimmed.first() in FORMULA_PREFIXES)
        val safe = if (needsFormulaEscape) "'$normalized" else normalized
        return "\"${safe.replace("\"", "\"\"")}\""
    }

    private companion object {
        const val MAX_PDF_SECTION_ROWS = 500
        const val MAX_PDF_LINE_CHARS = 90
        val FORMULA_PREFIXES = charArrayOf('=', '+', '-', '@')
    }
}
