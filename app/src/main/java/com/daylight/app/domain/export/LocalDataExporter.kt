package com.daylight.app.domain.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.daylight.app.core.preferences.UserPreferencesRepository
import com.daylight.app.core.utilities.DaylightFormatters
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.HourlyUsageDao
import com.daylight.app.data.dao.PersonalNoteDao
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.domain.insights.GoalStreaksSummary
import com.daylight.app.domain.insights.InsightsEngine
import com.daylight.app.domain.sleep.SleepSegmentType
import com.daylight.app.domain.sleep.SleepSessionType
import com.daylight.app.domain.sleep.SleepTimelineCodec
import com.daylight.app.domain.usage.UsageMetricsCalculator
import com.daylight.app.system.usage.PackageMetadataResolver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

enum class ExportRange(val daysBack: Int?, val label: String) {
    LAST_7_DAYS(7, "Last 7 days"),
    LAST_30_DAYS(30, "Last 30 days"),
    ALL_HISTORY(null, "All history"),
}

data class ExportSnapshot(
    val exportedAtMillis: Long,
    val zoneId: ZoneId,
    val sleepSessions: List<SleepSessionEntity>,
    val dailyUsages: List<DailyUsageEntity>,
    val appUsages: List<Pair<AppUsageEntity, String>>,
    val notes: List<PersonalNoteEntity>,
    val range: ExportRange = ExportRange.ALL_HISTORY,
    val hourlyUsages: List<HourlyUsageEntity> = emptyList(),
    val screenGoalMinutes: Int? = null,
    val sleepGoalMinutes: Int? = null,
    val streaks: GoalStreaksSummary = GoalStreaksSummary(),
)

data class PdfReportLine(
    val text: String,
    val style: PdfLineStyle = PdfLineStyle.BODY,
    val extraGapPx: Float = 0f,
    val barProgress: Float? = null,
    val barAccentSleep: Boolean = false,
)

enum class PdfLineStyle { TITLE, SECTION, BODY }

@Singleton
class LocalDataExporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sleepSessionDao: SleepSessionDao,
    private val dailyUsageDao: DailyUsageDao,
    private val appUsageDao: AppUsageDao,
    private val personalNoteDao: PersonalNoteDao,
    private val hourlyUsageDao: HourlyUsageDao,
    private val preferencesRepository: UserPreferencesRepository,
    private val packageMetadataResolver: PackageMetadataResolver,
    private val timeProvider: TimeProvider,
) {
    suspend fun collectSnapshot(range: ExportRange = ExportRange.ALL_HISTORY): ExportSnapshot =
        withContext(Dispatchers.IO) {
            val today = timeProvider.todayDate()
            val cutoffDate = range.daysBack?.let { today.minusDays((it - 1).toLong()).toString() }

            val allSleep = sleepSessionDao.observeAllActive().first()
            val allDaily = dailyUsageDao.observeAll().first()
            val allHourly = hourlyUsageDao.observeAll().first()
            val allApps = appUsageDao.observeAll().first()
            val allNotes = personalNoteDao.observeAll().first()
            val prefs = preferencesRepository.preferencesFlow.first()

            val sleep = if (cutoffDate == null) allSleep else allSleep.filter { it.wakeDate >= cutoffDate }
            val daily = if (cutoffDate == null) allDaily else allDaily.filter { it.date >= cutoffDate }
            val hourly = if (cutoffDate == null) allHourly else allHourly.filter { it.date >= cutoffDate }
            val apps = (if (cutoffDate == null) allApps else allApps.filter { it.date >= cutoffDate })
                .map { entity -> entity to packageMetadataResolver.resolve(entity.packageName).displayName }
            val notes = if (cutoffDate == null) allNotes else allNotes.filter { it.date >= cutoffDate }

            val streaks = InsightsEngine().computeGoalStreaks(
                dailyUsages = allDaily,
                sleepSessions = allSleep,
                dailyScreenGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
                sleepGoalMinutes = prefs.preferredSleepGoalMinutes,
                today = today,
            )

            ExportSnapshot(
                exportedAtMillis = timeProvider.nowMillis(),
                zoneId = timeProvider.zoneId(),
                sleepSessions = sleep,
                dailyUsages = daily,
                appUsages = apps,
                notes = notes,
                range = range,
                hourlyUsages = hourly,
                screenGoalMinutes = prefs.dailyScreenTimeGoalMinutes,
                sleepGoalMinutes = prefs.preferredSleepGoalMinutes,
                streaks = streaks,
            )
        }

    suspend fun exportCsvToUri(
        uri: Uri,
        range: ExportRange = ExportRange.ALL_HISTORY,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = collectSnapshot(range)
            val csv = buildCsvContent(snapshot)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(csv.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("Unable to open destination file stream")
            snapshot.sleepSessions.size + snapshot.dailyUsages.size + snapshot.notes.size
        }
    }

    suspend fun exportPdfToUri(
        uri: Uri,
        range: ExportRange = ExportRange.ALL_HISTORY,
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val snapshot = collectSnapshot(range)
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
        sb.appendLine("# Range,${csvCell(snapshot.range.label)}")
        sb.appendLine("# Exported At,${csvCell(DaylightFormatters.formatTimestamp(snapshot.exportedAtMillis, snapshot.zoneId))}")
        sb.appendLine("# Note: Sleep windows are estimated from phone inactivity and are not medical sleep.")
        sb.appendLine()

        val nightByDate = snapshot.hourlyUsages
            .filter { it.hourOfDay == 23 || it.hourOfDay in 0..5 }
            .groupBy { it.date }
            .mapValues { (_, rows) -> rows.sumOf { it.screenOnMinutes } }

        sb.appendLine("SECTION,RECORD_TYPE,DATE_OR_WAKE_DATE,PRIMARY_VALUE,SECONDARY_VALUE,DETAIL_1,DETAIL_2,DETAIL_3")
        for (s in snapshot.sleepSessions) {
            val spanMinutes = ((s.endTime - s.startTime).coerceAtLeast(0L) / 60_000L)
                .toInt()
                .coerceAtLeast(s.durationMinutes)
            val batteryNote = DaylightFormatters.formatSleepBatterySummary(
                s.batteryLevelStart,
                s.batteryLevelEnd,
                spanMinutes,
            )?.primaryText
            val timelineSummary = formatTimelineCompact(s, snapshot.zoneId)
            val preSleepLabel = s.lastPreSleepAppPackage?.let {
                "lastApp=${packageMetadataResolver.resolve(it).displayName}"
            }
            val pickupLabel = s.morningPickupDelayMinutes?.let { delay ->
                val app = s.firstPostWakeAppPackage?.let {
                    " (${packageMetadataResolver.resolve(it).displayName})"
                }.orEmpty()
                "morningPickup=${delay}m$app"
            }
            val detail3 = listOfNotNull(
                "${s.dataCompleteness}; span=${DaylightFormatters.formatDuration(spanMinutes)}; awake=${s.interruptionMinutes}m",
                batteryNote?.let { "battery=$it" },
                preSleepLabel,
                pickupLabel,
                timelineSummary?.let { "timeline=$it" },
                if (s.isManuallyEdited) "edited=true" else null,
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
            val nightMins = nightByDate[d.date]
            val detail3 = listOfNotNull(
                d.dataCompleteness,
                "unlocks=${d.sessionCount}",
                nightMins?.let { "nightUsage=${DaylightFormatters.formatDuration(it)}" },
            ).joinToString("; ")
            sb.appendLine(
                listOf(
                    "DAILY_USAGE",
                    "SCREEN_ON",
                    d.date,
                    DaylightFormatters.formatDuration(d.screenOnMinutes),
                    "Phone-free ${DaylightFormatters.formatDuration(d.phoneFreeMinutes)}",
                    d.firstInteraction?.let { DaylightFormatters.formatTimestamp(it, snapshot.zoneId) } ?: "N/A",
                    d.lastInteraction?.let { DaylightFormatters.formatTimestamp(it, snapshot.zoneId) } ?: "N/A",
                    detail3,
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
            "Range: ${snapshot.range.label} | Exported: ${DaylightFormatters.formatTimestamp(snapshot.exportedAtMillis, snapshot.zoneId)}".take(MAX_PDF_LINE_CHARS),
        )
        wrapPdfText(
            "Disclaimer: Sleep windows are estimates from phone inactivity, not medical diagnoses.",
        ).forEachIndexed { idx, chunk ->
            lines += PdfReportLine(
                text = chunk,
                extraGapPx = if (idx == 0) 0f else 8f,
            )
        }
        if (lines.lastOrNull()?.extraGapPx == 0f) {
            val last = lines.removeAt(lines.lastIndex)
            lines += last.copy(extraGapPx = 8f)
        }

        // Executive Summary
        lines += PdfReportLine("Executive Summary", PdfLineStyle.SECTION, 4f)
        val primarySleeps = snapshot.sleepSessions.filter { it.sessionType == SleepSessionType.PRIMARY_SLEEP.storageValue }
        val avgSleepMins = if (primarySleeps.isNotEmpty()) primarySleeps.sumOf { it.durationMinutes } / primarySleeps.size else null
        val avgScreenMins = if (snapshot.dailyUsages.isNotEmpty()) snapshot.dailyUsages.sumOf { it.screenOnMinutes } / snapshot.dailyUsages.size else null
        val totalByApp = snapshot.appUsages
            .groupBy { it.first.packageName to it.second }
            .mapValues { (_, list) -> list.sumOf { it.first.foregroundMinutes } }
            .entries
            .sortedByDescending { it.value }
        val topApp = totalByApp.firstOrNull()

        appendWrappedBody(
            lines,
            "Sleep: ${snapshot.sleepSessions.size} sessions" +
                (avgSleepMins?.let { " (Avg primary sleep: ${DaylightFormatters.formatDuration(it)})" } ?: ""),
        )
        appendWrappedBody(
            lines,
            "Screen time: ${snapshot.dailyUsages.size} days" +
                (avgScreenMins?.let { " (Daily avg: ${DaylightFormatters.formatDuration(it)})" } ?: ""),
        )
        if (topApp != null) {
            appendWrappedBody(
                lines,
                "Most-used app in range: ${topApp.key.second} (${DaylightFormatters.formatDuration(topApp.value)})",
            )
        }
        if (snapshot.screenGoalMinutes != null || snapshot.sleepGoalMinutes != null) {
            val parts = buildList {
                snapshot.screenGoalMinutes?.let {
                    add("Screen goal ${DaylightFormatters.formatDuration(it)} (streak ${snapshot.streaks.screenGoalStreakDays}d)")
                }
                snapshot.sleepGoalMinutes?.let {
                    add("Sleep goal ${DaylightFormatters.formatDuration(it)} (streak ${snapshot.streaks.sleepGoalStreakNights}n)")
                }
            }
            appendWrappedBody(lines, "Goals & streaks: ${parts.joinToString(" | ")}", extraGapAfter = 4f)
        }

        // Sleep Sessions
        lines += PdfReportLine("Estimated Sleep Sessions (${snapshot.sleepSessions.size})", PdfLineStyle.SECTION, 4f)
        if (snapshot.sleepSessions.isEmpty()) {
            lines += PdfReportLine("No estimated sleep sessions stored.")
        } else {
            val maxSleepMins = snapshot.sleepSessions.maxOfOrNull { it.durationMinutes }?.coerceAtLeast(480) ?: 480
            snapshot.sleepSessions.take(MAX_PDF_SECTION_ROWS).forEach { s ->
                val sessionZone = runCatching { java.time.ZoneId.of(s.zoneId) }.getOrDefault(snapshot.zoneId)
                val spanMinutes = ((s.endTime - s.startTime).coerceAtLeast(0L) / 60_000L)
                    .toInt()
                    .coerceAtLeast(s.durationMinutes)
                val windowText = "${DaylightFormatters.formatTimeOnly(s.startTime, sessionZone)}-${DaylightFormatters.formatTimeOnly(s.endTime, sessionZone)}"
                val awakePart = if (s.interruptionMinutes > 0) " (${DaylightFormatters.formatDuration(spanMinutes)} span, ${s.interruptionMinutes}m awake)" else ""
                val batteryNote = DaylightFormatters.formatSleepBatterySummary(
                    s.batteryLevelStart,
                    s.batteryLevelEnd,
                    spanMinutes,
                )?.primaryText?.let { " | Battery $it" }.orEmpty()
                val editedTag = if (s.isManuallyEdited) " | Edited" else ""
                appendWrappedBody(
                    lines,
                    "${s.wakeDate} | ${s.sessionType} | $windowText | ${DaylightFormatters.formatDuration(s.durationMinutes)}$awakePart | Conf ${s.confidenceScore}/100$batteryNote$editedTag",
                    barProgress = (s.durationMinutes.toFloat() / maxSleepMins.toFloat()).coerceIn(0.05f, 1f),
                    barAccentSleep = true,
                )
                val habitDetails = listOfNotNull(
                    s.lastPreSleepAppPackage?.let { "Last app before bed: ${packageMetadataResolver.resolve(it).displayName}" },
                    s.morningPickupDelayMinutes?.let { delay ->
                        val app = s.firstPostWakeAppPackage?.let { " (${packageMetadataResolver.resolve(it).displayName})" }.orEmpty()
                        "Morning pickup: ${delay}m$app"
                    },
                )
                if (habitDetails.isNotEmpty()) {
                    appendWrappedBody(lines, "  ${habitDetails.joinToString(" | ")}")
                }
                formatTimelineCompact(s, sessionZone)?.let { timeline ->
                    appendWrappedBody(lines, "  Night timeline: $timeline", extraGapAfter = 3f)
                }
            }
            if (snapshot.sleepSessions.size > MAX_PDF_SECTION_ROWS) {
                lines += PdfReportLine(
                    "Showing latest $MAX_PDF_SECTION_ROWS of ${snapshot.sleepSessions.size} sessions; export CSV for the full archive.",
                    extraGapPx = 4f,
                )
            }
        }

        // Daily Screen Time
        val nightByDate = snapshot.hourlyUsages
            .filter { it.hourOfDay == 23 || it.hourOfDay in 0..5 }
            .groupBy { it.date }
            .mapValues { (_, rows) -> rows.sumOf { it.screenOnMinutes } }
        lines += PdfReportLine("Daily Screen Time (${snapshot.dailyUsages.size})", PdfLineStyle.SECTION, 4f)
        if (snapshot.dailyUsages.isEmpty()) {
            lines += PdfReportLine("No daily usage summaries stored.")
        } else {
            val maxDailyMins = snapshot.dailyUsages.maxOfOrNull { it.screenOnMinutes }?.coerceAtLeast(180) ?: 180
            snapshot.dailyUsages.take(MAX_PDF_SECTION_ROWS).forEach { d ->
                val firstStr = d.firstInteraction?.let { DaylightFormatters.formatTimeOnly(it, snapshot.zoneId) } ?: "N/A"
                val lastStr = d.lastInteraction?.let { DaylightFormatters.formatTimeOnly(it, snapshot.zoneId) } ?: "N/A"
                val nightStr = nightByDate[d.date]?.let { " | Night ${DaylightFormatters.formatDuration(it)}" }.orEmpty()
                appendWrappedBody(
                    lines,
                    "${d.date} | Screen: ${DaylightFormatters.formatDuration(d.screenOnMinutes)} | Break: ${DaylightFormatters.formatDuration(d.phoneFreeMinutes)} | ${d.sessionCount} unlocks | $firstStr-$lastStr$nightStr",
                    barProgress = (d.screenOnMinutes.toFloat() / maxDailyMins.toFloat()).coerceIn(0.05f, 1f),
                    barAccentSleep = false,
                )
            }
            if (snapshot.dailyUsages.size > MAX_PDF_SECTION_ROWS) {
                lines += PdfReportLine(
                    "Showing latest $MAX_PDF_SECTION_ROWS of ${snapshot.dailyUsages.size} daily summaries; export CSV for the full archive.",
                    extraGapPx = 4f,
                )
            }
        }

        // App Usage Totals + Breakdown
        if (totalByApp.isNotEmpty()) {
            val grandTotalApps = totalByApp.sumOf { it.value }.coerceAtLeast(1)
            val topMax = totalByApp.first().value.coerceAtLeast(1)
            lines += PdfReportLine("Most-Used Apps Summary (Top ${minOf(10, totalByApp.size)})", PdfLineStyle.SECTION, 4f)
            totalByApp.take(10).forEach { (key, mins) ->
                val pct = ((mins * 100.0) / grandTotalApps).toInt().coerceIn(if (mins > 0) 1 else 0, 100)
                appendWrappedBody(
                    lines,
                    "${key.second} (${key.first}): ${DaylightFormatters.formatDuration(mins)} ($pct%)",
                    barProgress = (mins.toFloat() / topMax.toFloat()).coerceIn(0.05f, 1f),
                    barAccentSleep = false,
                )
            }
        }

        lines += PdfReportLine("Daily App Usage Log (${snapshot.appUsages.size})", PdfLineStyle.SECTION, 4f)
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
        val footerReservedHeight = 28f
        val lineHeight = 15f
        val barHeight = 4.5f
        val barExtraStep = 9f

        val titlePaint = Paint().apply {
            color = Color.rgb(15, 27, 43)
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.rgb(20, 100, 130)
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isAntiAlias = true
        }
        val footerPaint = Paint().apply {
            color = Color.GRAY
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            isAntiAlias = true
        }
        val trackPaint = Paint().apply {
            color = Color.rgb(225, 234, 242)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val usageBarPaint = Paint().apply {
            color = Color.rgb(27, 122, 158)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val sleepBarPaint = Paint().apply {
            color = Color.rgb(84, 104, 212)
            style = Paint.Style.FILL
            isAntiAlias = true
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(214, 226, 238)
            strokeWidth = 0.8f
        }

        // Pre-paginate lines cleanly so every page renders accurate "Page X of Y" footer
        val maxContentBottom = pageHeight - margin - footerReservedHeight
        val pages = mutableListOf<List<PdfReportLine>>()
        var currentPageLines = mutableListOf<PdfReportLine>()
        var simulatedY = margin + 12f
        for (line in lines) {
            if (line.style == PdfLineStyle.SECTION && simulatedY > margin + 20f) {
                simulatedY += 8f
            }
            val heightNeeded = lineHeight + line.extraGapPx + if (line.barProgress != null) barExtraStep else 0f
            if (simulatedY + heightNeeded > maxContentBottom && currentPageLines.isNotEmpty()) {
                pages += currentPageLines
                currentPageLines = mutableListOf()
                simulatedY = margin + 12f
            }
            currentPageLines += line
            simulatedY += heightNeeded
        }
        if (currentPageLines.isNotEmpty()) {
            pages += currentPageLines
        }
        if (pages.isEmpty()) {
            pages += listOf(PdfReportLine("Daylight — Offline Personal Report", PdfLineStyle.TITLE))
        }

        val totalPages = pages.size
        pages.forEachIndexed { pageIndex, pageLines ->
            val pageNumber = pageIndex + 1
            val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
            val canvas = page.canvas
            var y = margin + 12f
            for (line in pageLines) {
                if (line.style == PdfLineStyle.SECTION && y > margin + 20f) {
                    y += 8f
                }
                val paint = when (line.style) {
                    PdfLineStyle.TITLE -> titlePaint
                    PdfLineStyle.SECTION -> sectionPaint
                    PdfLineStyle.BODY -> bodyPaint
                }
                canvas.drawText(line.text, margin, y, paint)
                if (line.style == PdfLineStyle.SECTION) {
                    canvas.drawLine(margin, y + 3.5f, pageWidth - margin, y + 3.5f, dividerPaint)
                }
                if (line.barProgress != null) {
                    val barTop = y + 4f
                    val trackWidth = (pageWidth - margin * 2f).coerceAtLeast(100f)
                    canvas.drawRoundRect(
                        margin,
                        barTop,
                        margin + trackWidth,
                        barTop + barHeight,
                        2.5f,
                        2.5f,
                        trackPaint,
                    )
                    val filledWidth = (trackWidth * line.barProgress.coerceIn(0.03f, 1f))
                    canvas.drawRoundRect(
                        margin,
                        barTop,
                        margin + filledWidth,
                        barTop + barHeight,
                        2.5f,
                        2.5f,
                        if (line.barAccentSleep) sleepBarPaint else usageBarPaint,
                    )
                    y += barExtraStep
                }
                y += lineHeight + line.extraGapPx
            }
            val footerY = pageHeight - 20f
            canvas.drawLine(margin, footerY - 10f, pageWidth - margin, footerY - 10f, dividerPaint)
            canvas.drawText(
                "Daylight Offline Report · ${snapshot.range.label} · Page $pageNumber of $totalPages",
                margin,
                footerY,
                footerPaint,
            )
            document.finishPage(page)
        }

        try {
            document.writeTo(outputStream)
        } finally {
            document.close()
        }
    }

    private fun formatTimelineCompact(session: SleepSessionEntity, zoneId: ZoneId): String? {
        val segments = SleepTimelineCodec.decode(session.timelineSegments)
        if (segments.isEmpty()) return null
        return segments.joinToString(", ") { seg ->
            val label = if (seg.type == SleepSegmentType.SLEEP) "Sleep" else "Awake"
            "$label ${DaylightFormatters.formatTimeOnly(seg.startTime, zoneId)}-${DaylightFormatters.formatTimeOnly(seg.endTime, zoneId)}"
        }
    }

    private fun appendWrappedBody(
        target: MutableList<PdfReportLine>,
        text: String,
        extraGapAfter: Float = 0f,
        barProgress: Float? = null,
        barAccentSleep: Boolean = false,
    ) {
        val wrapped = wrapPdfText(text)
        wrapped.forEachIndexed { idx, chunk ->
            val isLast = idx == wrapped.lastIndex
            val gap = if (isLast) extraGapAfter else 0f
            target += PdfReportLine(
                text = chunk,
                extraGapPx = gap,
                barProgress = if (isLast) barProgress else null,
                barAccentSleep = if (isLast) barAccentSleep else false,
            )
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
