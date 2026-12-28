package com.daylight.app.domain.export

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.daylight.app.core.database.DaylightDatabase
import com.daylight.app.core.utilities.TimeProvider
import com.daylight.app.data.dao.AppUsageDao
import com.daylight.app.data.dao.DailyUsageDao
import com.daylight.app.data.dao.HourlyUsageDao
import com.daylight.app.data.dao.PersonalNoteDao
import com.daylight.app.data.dao.SleepSessionDao
import com.daylight.app.data.entities.AppLimitEntity
import com.daylight.app.data.entities.AppUsageEntity
import com.daylight.app.data.entities.DailyUsageEntity
import com.daylight.app.data.entities.HourlyUsageEntity
import com.daylight.app.data.entities.PersonalNoteEntity
import com.daylight.app.data.entities.SleepSessionEntity
import com.daylight.app.data.repository.SleepRepository
import com.daylight.app.domain.sleep.SleepTimelineCodec
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

data class BackupRestoreSummary(
    val sleepSessionsRestored: Int = 0,
    val dailyUsageRestored: Int = 0,
    val hourlyUsageRestored: Int = 0,
    val appUsageRestored: Int = 0,
    val notesRestored: Int = 0,
    val appLimitsRestored: Int = 0,
    val skippedDuplicatesOrDeleted: Int = 0,
) {
    val totalRestored: Int
        get() = sleepSessionsRestored +
            dailyUsageRestored +
            hourlyUsageRestored +
            appUsageRestored +
            notesRestored +
            appLimitsRestored
}

@Singleton
class LocalBackupManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: DaylightDatabase,
    private val sleepSessionDao: SleepSessionDao,
    private val sleepRepository: SleepRepository,
    private val dailyUsageDao: DailyUsageDao,
    private val hourlyUsageDao: HourlyUsageDao,
    private val appUsageDao: AppUsageDao,
    private val personalNoteDao: PersonalNoteDao,
    private val timeProvider: TimeProvider,
) {

    suspend fun exportJsonBackupToUri(uri: Uri): Result<Unit> = runCatching {
        val jsonPayload = buildBackupJson()
        withContext(Dispatchers.IO) {
            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: error("Unable to open backup export destination")
            outputStream.bufferedWriter(StandardCharsets.UTF_8).use { writer ->
                writer.write(jsonPayload)
            }
        }
    }

    suspend fun importJsonBackupFromUri(uri: Uri): Result<BackupRestoreSummary> {
        val rawJson = runCatching {
            withContext(Dispatchers.IO) {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: error("Unable to open backup file")
                inputStream.use { stream ->
                    val buffer = ByteArray(8192)
                    val out = ByteArrayOutputStream()
                    var totalBytes = 0
                    while (true) {
                        val read = stream.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        if (totalBytes > MAX_BACKUP_BYTES) {
                            throw IllegalArgumentException("Backup file exceeds 10 MB limit")
                        }
                        out.write(buffer, 0, read)
                    }
                    String(out.toByteArray(), StandardCharsets.UTF_8)
                }
            }
        }.getOrElse { error ->
            return Result.failure(error)
        }
        return restoreFromJson(rawJson)
    }

    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        val sleepSessions = sleepSessionDao.observeAllActive().first()
        val dailyUsage = dailyUsageDao.observeAll().first()
        val hourlyUsage = hourlyUsageDao.observeAll().first()
        val appUsage = appUsageDao.observeAll().first()
        val notes = personalNoteDao.observeAll().first()
        val appLimits = database.appLimitDao().getAll()

        val root = JSONObject().apply {
            put("formatVersion", CURRENT_FORMAT_VERSION)
            put("appId", EXPECTED_APP_ID)
            put("exportedAtMillis", timeProvider.nowMillis())
            put(
                "sleepSessions",
                JSONArray().apply {
                    sleepSessions.forEach { session ->
                        put(
                            JSONObject().apply {
                                put("id", session.id)
                                put("startTime", session.startTime)
                                put("endTime", session.endTime)
                                put("wakeDate", session.wakeDate)
                                put("durationMinutes", session.durationMinutes)
                                put("confidenceScore", session.confidenceScore)
                                put("confidenceBreakdown", session.confidenceBreakdown)
                                put("interruptionMinutes", session.interruptionMinutes)
                                put("interruptionCount", session.interruptionCount)
                                put("sessionType", session.sessionType)
                                put("dataCompleteness", session.dataCompleteness)
                                put("detectionMethod", session.detectionMethod)
                                put("batteryLevelStart", session.batteryLevelStart ?: JSONObject.NULL)
                                put("batteryLevelEnd", session.batteryLevelEnd ?: JSONObject.NULL)
                                put("zoneId", session.zoneId)
                                put("isManuallyEdited", session.isManuallyEdited)
                                put("createdAt", session.createdAt)
                                if (session.timelineSegments.isNotEmpty()) {
                                    put("timelineSegments", session.timelineSegments)
                                }
                                session.lastPreSleepAppPackage?.let { put("lastPreSleepAppPackage", it) }
                                session.firstPostWakeAppPackage?.let { put("firstPostWakeAppPackage", it) }
                                session.morningPickupDelayMinutes?.let { put("morningPickupDelayMinutes", it) }
                            },
                        )
                    }
                },
            )
            put(
                "dailyUsage",
                JSONArray().apply {
                    dailyUsage.forEach { day ->
                        put(
                            JSONObject().apply {
                                put("date", day.date)
                                put("screenOnMinutes", day.screenOnMinutes)
                                put("firstInteraction", day.firstInteraction ?: JSONObject.NULL)
                                put("lastInteraction", day.lastInteraction ?: JSONObject.NULL)
                                put("sessionCount", day.sessionCount)
                                put("phoneFreeMinutes", day.phoneFreeMinutes)
                                put("dataCompleteness", day.dataCompleteness)
                                put("updatedAt", day.updatedAt)
                            },
                        )
                    }
                },
            )
            put(
                "hourlyUsage",
                JSONArray().apply {
                    hourlyUsage.forEach { hour ->
                        put(
                            JSONObject().apply {
                                put("date", hour.date)
                                put("hourOfDay", hour.hourOfDay)
                                put("screenOnMinutes", hour.screenOnMinutes)
                                put("unlockCount", hour.unlockCount)
                            },
                        )
                    }
                },
            )
            put(
                "appUsage",
                JSONArray().apply {
                    appUsage.forEach { app ->
                        put(
                            JSONObject().apply {
                                put("date", app.date)
                                put("packageName", app.packageName)
                                put("foregroundMinutes", app.foregroundMinutes)
                            },
                        )
                    }
                },
            )
            put(
                "personalNotes",
                JSONArray().apply {
                    notes.forEach { note ->
                        put(
                            JSONObject().apply {
                                put("date", note.date)
                                put("sleepSessionId", note.sleepSessionId ?: JSONObject.NULL)
                                put("title", note.title)
                                put("content", note.content)
                                put("createdAt", note.createdAt)
                                put("updatedAt", note.updatedAt)
                            },
                        )
                    }
                },
            )
            put(
                "appLimits",
                JSONArray().apply {
                    appLimits.forEach { limit ->
                        put(
                            JSONObject().apply {
                                put("packageName", limit.packageName)
                                put("dailyLimitMinutes", limit.dailyLimitMinutes)
                                put("updatedAt", limit.updatedAt)
                            },
                        )
                    }
                },
            )
        }
        root.toString(2)
    }

    suspend fun restoreFromJson(rawJson: String): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        val payloadBytes = rawJson.toByteArray(StandardCharsets.UTF_8)
        if (payloadBytes.size > MAX_BACKUP_BYTES) {
            return@withContext Result.failure(IllegalArgumentException("Backup payload exceeds 10 MB limit"))
        }
        if (rawJson.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Backup file is empty"))
        }

        val root = try {
            JSONObject(rawJson)
        } catch (_: JSONException) {
            return@withContext Result.failure(IllegalArgumentException("Invalid JSON backup format"))
        }

        val formatVersion = root.optInt("formatVersion", -1)
        if (formatVersion != CURRENT_FORMAT_VERSION) {
            return@withContext Result.failure(IllegalArgumentException("Unsupported backup version"))
        }

        val appId = root.optString("appId", EXPECTED_APP_ID)
        if (appId.isNotBlank() && appId != EXPECTED_APP_ID) {
            return@withContext Result.failure(IllegalArgumentException("Backup does not belong to Daylight"))
        }

        val hasAnySection = EXPECTED_SECTIONS.any { root.has(it) }
        if (!hasAnySection) {
            return@withContext Result.failure(IllegalArgumentException("Backup contains no Daylight data sections"))
        }

        val parsed = runCatching { parseValidatedPayload(root) }
            .getOrElse { error ->
                return@withContext Result.failure(error)
            }

        val summary = database.withTransaction {
            val now = timeProvider.nowMillis()
            var skipped = parsed.rejectedCount

            val existingActiveSessions = sleepSessionDao.observeAllActive().first()
            val validSessionIds = existingActiveSessions.map { it.id }.toMutableSet()
            val restoredSessionIdMap = mutableMapOf<Long, Long>()
            var restoredSleepCount = 0

            parsed.sleepSessions.forEach { parsedSession ->
                val entity = parsedSession.entity
                val suppressed = sleepRepository.isSuppressedByTombstone(entity.startTime, entity.endTime)
                val overlappingActive = sleepSessionDao.getOverlappingIncludingDeleted(entity.startTime, entity.endTime)
                    .firstOrNull { existing ->
                        !existing.isDeleted && isSameOrOverlappingSession(entity, existing)
                    }

                if (suppressed || overlappingActive != null) {
                    skipped += 1
                    if (overlappingActive != null && parsedSession.originalId > 0L) {
                        restoredSessionIdMap[parsedSession.originalId] = overlappingActive.id
                    }
                } else {
                    val insertedId = sleepSessionDao.upsert(entity.copy(id = 0L, createdAt = entity.createdAt.coerceAtLeast(1L)))
                    validSessionIds += insertedId
                    if (parsedSession.originalId > 0L) {
                        restoredSessionIdMap[parsedSession.originalId] = insertedId
                    }
                    restoredSleepCount += 1
                }
            }

            val existingDailyDates = dailyUsageDao.observeAll().first().map { it.date }.toHashSet()
            val dailyToInsert = mutableListOf<DailyUsageEntity>()
            parsed.dailyUsage.forEach { day ->
                if (existingDailyDates.add(day.date)) {
                    dailyToInsert += day.copy(updatedAt = day.updatedAt.coerceAtLeast(now))
                } else {
                    skipped += 1
                }
            }
            if (dailyToInsert.isNotEmpty()) {
                dailyUsageDao.upsertAll(dailyToInsert)
            }

            val existingHourlyKeys = hourlyUsageDao.observeAll().first()
                .map { it.date to it.hourOfDay }
                .toHashSet()
            val hourlyToInsert = mutableListOf<HourlyUsageEntity>()
            parsed.hourlyUsage.forEach { hour ->
                if (existingHourlyKeys.add(hour.date to hour.hourOfDay)) {
                    hourlyToInsert += hour
                } else {
                    skipped += 1
                }
            }
            if (hourlyToInsert.isNotEmpty()) {
                hourlyUsageDao.upsertAll(hourlyToInsert)
            }

            val existingAppKeys = appUsageDao.observeAll().first()
                .map { it.date to it.packageName }
                .toHashSet()
            val appToInsert = mutableListOf<AppUsageEntity>()
            parsed.appUsage.forEach { app ->
                if (existingAppKeys.add(app.date to app.packageName)) {
                    appToInsert += app.copy(id = 0L)
                } else {
                    skipped += 1
                }
            }
            if (appToInsert.isNotEmpty()) {
                appUsageDao.upsertAll(appToInsert)
            }

            val existingNoteSignatures = personalNoteDao.observeAll().first()
                .map { Triple(it.date, it.title, it.content) }
                .toHashSet()
            var restoredNotesCount = 0
            parsed.personalNotes.forEach { note ->
                val signature = Triple(note.date, note.title, note.content)
                if (!existingNoteSignatures.add(signature)) {
                    skipped += 1
                } else {
                    val mappedSessionId = note.sleepSessionId?.let { originalId ->
                        restoredSessionIdMap[originalId] ?: originalId.takeIf { it in validSessionIds }
                    }
                    personalNoteDao.insert(
                        note.copy(
                            id = 0L,
                            sleepSessionId = mappedSessionId,
                            createdAt = note.createdAt.coerceAtLeast(1L),
                            updatedAt = note.updatedAt.coerceAtLeast(1L),
                        ),
                    )
                    restoredNotesCount += 1
                }
            }

            val existingLimitPkgs = database.appLimitDao().getAll().map { it.packageName }.toHashSet()
            val limitsToInsert = mutableListOf<AppLimitEntity>()
            parsed.appLimits.forEach { limit ->
                if (existingLimitPkgs.add(limit.packageName)) {
                    limitsToInsert += limit
                } else {
                    skipped += 1
                }
            }
            if (limitsToInsert.isNotEmpty()) {
                database.appLimitDao().upsertAll(limitsToInsert)
            }

            BackupRestoreSummary(
                sleepSessionsRestored = restoredSleepCount,
                dailyUsageRestored = dailyToInsert.size,
                hourlyUsageRestored = hourlyToInsert.size,
                appUsageRestored = appToInsert.size,
                notesRestored = restoredNotesCount,
                appLimitsRestored = limitsToInsert.size,
                skippedDuplicatesOrDeleted = skipped,
            )
        }

        Result.success(summary)
    }

    private fun parseValidatedPayload(root: JSONObject): ParsedBackupPayload {
        var rejected = 0

        val sleepArray = optionalArray(root, "sleepSessions")
        val sleepSessions = mutableListOf<ParsedSleepSession>()
        for (i in 0 until sleepArray.length()) {
            val obj = sleepArray.optJSONObject(i)
            val parsed = obj?.let(::parseSleepSession)
            if (parsed != null) {
                sleepSessions += parsed
            } else {
                rejected += 1
            }
        }

        val dailyArray = optionalArray(root, "dailyUsage")
        val dailyUsage = mutableListOf<DailyUsageEntity>()
        for (i in 0 until dailyArray.length()) {
            val obj = dailyArray.optJSONObject(i)
            val parsed = obj?.let(::parseDailyUsage)
            if (parsed != null) {
                dailyUsage += parsed
            } else {
                rejected += 1
            }
        }

        val hourlyArray = optionalArray(root, "hourlyUsage")
        val hourlyUsage = mutableListOf<HourlyUsageEntity>()
        for (i in 0 until hourlyArray.length()) {
            val obj = hourlyArray.optJSONObject(i)
            val parsed = obj?.let(::parseHourlyUsage)
            if (parsed != null) {
                hourlyUsage += parsed
            } else {
                rejected += 1
            }
        }

        val appArray = optionalArray(root, "appUsage")
        val appUsage = mutableListOf<AppUsageEntity>()
        for (i in 0 until appArray.length()) {
            val obj = appArray.optJSONObject(i)
            val parsed = obj?.let(::parseAppUsage)
            if (parsed != null) {
                appUsage += parsed
            } else {
                rejected += 1
            }
        }

        val noteArray = optionalArray(root, "personalNotes")
        val personalNotes = mutableListOf<PersonalNoteEntity>()
        for (i in 0 until noteArray.length()) {
            val obj = noteArray.optJSONObject(i)
            val parsed = obj?.let(::parsePersonalNote)
            if (parsed != null) {
                personalNotes += parsed
            } else {
                rejected += 1
            }
        }

        val limitArray = optionalArray(root, "appLimits")
        val appLimits = mutableListOf<AppLimitEntity>()
        for (i in 0 until limitArray.length()) {
            val obj = limitArray.optJSONObject(i)
            val parsed = obj?.let(::parseAppLimit)
            if (parsed != null) {
                appLimits += parsed
            } else {
                rejected += 1
            }
        }

        return ParsedBackupPayload(
            sleepSessions = sleepSessions,
            dailyUsage = dailyUsage,
            hourlyUsage = hourlyUsage,
            appUsage = appUsage,
            personalNotes = personalNotes,
            appLimits = appLimits,
            rejectedCount = rejected,
        )
    }

    private fun optionalArray(root: JSONObject, key: String): JSONArray {
        if (!root.has(key) || root.isNull(key)) return JSONArray()
        val array = root.optJSONArray(key)
            ?: throw IllegalArgumentException("Section '$key' must be an array")
        if (array.length() > MAX_ENTRIES_PER_SECTION) {
            throw IllegalArgumentException("Section '$key' exceeds maximum record limit")
        }
        return array
    }

    private fun parseSleepSession(obj: JSONObject): ParsedSleepSession? {
        val originalId = obj.optLong("id", 0L).coerceAtLeast(0L)
        val startTime = obj.optLong("startTime", -1L)
        val endTime = obj.optLong("endTime", -1L)
        val wakeDate = parseValidDate(obj.optString("wakeDate", "")) ?: return null
        if (startTime <= 0L || endTime <= startTime) return null

        val computedMinutes = ((endTime - startTime) / 60_000L).toInt().coerceIn(1, MAX_SLEEP_MINUTES)
        val durationMinutes = obj.optInt("durationMinutes", computedMinutes).coerceIn(1, MAX_SLEEP_MINUTES)
        val confidenceScore = obj.optInt("confidenceScore", 0).coerceIn(0, 100)
        val interruptionMinutes = obj.optInt("interruptionMinutes", 0).coerceIn(0, 240)
        val interruptionCount = obj.optInt("interruptionCount", 0).coerceIn(0, 50)
        val sessionType = obj.optString("sessionType", "PRIMARY_SLEEP").let { raw ->
            if (raw in VALID_SESSION_TYPES) raw else "PRIMARY_SLEEP"
        }
        val dataCompleteness = sanitizeShortText(obj.optString("dataCompleteness", "PARTIAL"), 40)
            .ifBlank { "PARTIAL" }
        val confidenceBreakdown = sanitizeShortText(obj.optString("confidenceBreakdown", ""), 160)
        val detectionMethod = sanitizeShortText(obj.optString("detectionMethod", "BACKUP_RESTORE"), 80)
            .ifBlank { "BACKUP_RESTORE" }
        val batteryStart = if (obj.isNull("batteryLevelStart")) null else obj.optInt("batteryLevelStart", -1).takeIf { it in 0..100 }
        val batteryEnd = if (obj.isNull("batteryLevelEnd")) null else obj.optInt("batteryLevelEnd", -1).takeIf { it in 0..100 }
        val zoneId = parseValidZoneId(obj.optString("zoneId", ""))
        val createdAt = obj.optLong("createdAt", startTime).coerceAtLeast(1L)
        val rawSegments = if (obj.isNull("timelineSegments")) "" else obj.optString("timelineSegments", "")
        val timelineSegments = SleepTimelineCodec.encode(SleepTimelineCodec.decode(rawSegments))
        val lastPreSleepApp = if (obj.isNull("lastPreSleepAppPackage")) {
            null
        } else {
            sanitizePackageName(obj.optString("lastPreSleepAppPackage", ""))
        }
        val firstPostWakeApp = if (obj.isNull("firstPostWakeAppPackage")) {
            null
        } else {
            sanitizePackageName(obj.optString("firstPostWakeAppPackage", ""))
        }
        val morningPickupDelay = if (!obj.has("morningPickupDelayMinutes") || obj.isNull("morningPickupDelayMinutes")) {
            null
        } else {
            obj.optInt("morningPickupDelayMinutes", -1).takeIf { it in 0..180 }
        }

        return ParsedSleepSession(
            originalId = originalId,
            entity = SleepSessionEntity(
                id = 0L,
                startTime = startTime,
                endTime = endTime,
                wakeDate = wakeDate,
                durationMinutes = durationMinutes,
                confidenceScore = confidenceScore,
                confidenceBreakdown = confidenceBreakdown,
                interruptionMinutes = interruptionMinutes,
                interruptionCount = interruptionCount,
                sessionType = sessionType,
                dataCompleteness = dataCompleteness,
                detectionMethod = detectionMethod,
                batteryLevelStart = batteryStart,
                batteryLevelEnd = batteryEnd,
                zoneId = zoneId,
                isManuallyEdited = obj.optBoolean("isManuallyEdited", false),
                isDeleted = false,
                deletedAt = null,
                createdAt = createdAt,
                timelineSegments = timelineSegments,
                lastPreSleepAppPackage = lastPreSleepApp,
                firstPostWakeAppPackage = firstPostWakeApp,
                morningPickupDelayMinutes = morningPickupDelay,
            ),
        )
    }

    private fun parseDailyUsage(obj: JSONObject): DailyUsageEntity? {
        val date = parseValidDate(obj.optString("date", "")) ?: return null
        val screenOnMinutes = obj.optInt("screenOnMinutes", 0).coerceIn(0, MAX_DAILY_MINUTES)
        val firstInteraction = if (obj.isNull("firstInteraction")) null else obj.optLong("firstInteraction", -1L).takeIf { it > 0L }
        val lastInteraction = if (obj.isNull("lastInteraction")) null else obj.optLong("lastInteraction", -1L).takeIf { it > 0L }
        if (firstInteraction != null && lastInteraction != null && lastInteraction < firstInteraction) return null
        val sessionCount = obj.optInt("sessionCount", 0).coerceIn(0, 10_000)
        val phoneFreeMinutes = obj.optInt("phoneFreeMinutes", 0).coerceIn(0, MAX_DAILY_MINUTES)
        val dataCompleteness = sanitizeShortText(obj.optString("dataCompleteness", "PARTIAL"), 40)
            .ifBlank { "PARTIAL" }
        val updatedAt = obj.optLong("updatedAt", 0L).coerceAtLeast(0L)

        return DailyUsageEntity(
            date = date,
            screenOnMinutes = screenOnMinutes,
            firstInteraction = firstInteraction,
            lastInteraction = lastInteraction,
            sessionCount = sessionCount,
            phoneFreeMinutes = phoneFreeMinutes,
            dataCompleteness = dataCompleteness,
            updatedAt = updatedAt,
        )
    }

    private fun parseHourlyUsage(obj: JSONObject): HourlyUsageEntity? {
        val date = parseValidDate(obj.optString("date", "")) ?: return null
        val hourOfDay = obj.optInt("hourOfDay", -1)
        if (hourOfDay !in 0..23) return null
        val screenOnMinutes = obj.optInt("screenOnMinutes", 0).coerceIn(0, 60)
        val unlockCount = obj.optInt("unlockCount", 0).coerceIn(0, 2_000)
        return HourlyUsageEntity(
            date = date,
            hourOfDay = hourOfDay,
            screenOnMinutes = screenOnMinutes,
            unlockCount = unlockCount,
        )
    }

    private fun parseAppUsage(obj: JSONObject): AppUsageEntity? {
        val date = parseValidDate(obj.optString("date", "")) ?: return null
        val packageName = sanitizePackageName(obj.optString("packageName", "")) ?: return null
        val foregroundMinutes = obj.optInt("foregroundMinutes", 0).coerceIn(0, MAX_DAILY_MINUTES)
        return AppUsageEntity(
            id = 0L,
            date = date,
            packageName = packageName,
            foregroundMinutes = foregroundMinutes,
        )
    }

    private fun parsePersonalNote(obj: JSONObject): PersonalNoteEntity? {
        val date = parseValidDate(obj.optString("date", "")) ?: return null
        val rawTitle = sanitizeMultilineText(obj.optString("title", ""), MAX_NOTE_TITLE_CHARS, allowNewlines = false)
        val rawContent = sanitizeMultilineText(obj.optString("content", ""), MAX_NOTE_CONTENT_CHARS, allowNewlines = true)
        if (rawTitle.isBlank() && rawContent.isBlank()) return null

        val sleepSessionId = if (obj.isNull("sleepSessionId")) {
            null
        } else {
            obj.optLong("sleepSessionId", -1L).takeIf { it > 0L }
        }
        val now = timeProvider.nowMillis()
        val createdAt = obj.optLong("createdAt", now).coerceAtLeast(1L)
        val updatedAt = obj.optLong("updatedAt", createdAt).coerceAtLeast(createdAt)

        return PersonalNoteEntity(
            id = 0L,
            date = date,
            sleepSessionId = sleepSessionId,
            title = rawTitle.ifBlank { "Note" },
            content = rawContent,
            createdAt = createdAt,
            updatedAt = updatedAt,
        )
    }

    private fun parseAppLimit(obj: JSONObject): AppLimitEntity? {
        val packageName = sanitizePackageName(obj.optString("packageName", "")) ?: return null
        val limitMinutes = obj.optInt("dailyLimitMinutes", -1)
        if (limitMinutes !in 5..720) return null
        val updatedAt = obj.optLong("updatedAt", timeProvider.nowMillis()).coerceAtLeast(1L)
        return AppLimitEntity(
            packageName = packageName,
            dailyLimitMinutes = limitMinutes,
            updatedAt = updatedAt,
        )
    }

    private fun isSameOrOverlappingSession(candidate: SleepSessionEntity, existing: SleepSessionEntity): Boolean {
        if (candidate.startTime == existing.startTime && candidate.endTime == existing.endTime) {
            return true
        }
        val overlapStart = max(candidate.startTime, existing.startTime)
        val overlapEnd = min(candidate.endTime, existing.endTime)
        val overlap = (overlapEnd - overlapStart).coerceAtLeast(0L)
        if (overlap == 0L) return false
        val candidateDur = (candidate.endTime - candidate.startTime).coerceAtLeast(1L)
        val existingDur = (existing.endTime - existing.startTime).coerceAtLeast(1L)
        val maxOverlapRatio = max(
            overlap.toDouble() / candidateDur.toDouble(),
            overlap.toDouble() / existingDur.toDouble(),
        )
        return maxOverlapRatio >= 0.70
    }

    private fun parseValidDate(raw: String): String? =
        runCatching { LocalDate.parse(raw.trim()).toString() }.getOrNull()

    private fun parseValidZoneId(raw: String): String =
        runCatching { ZoneId.of(raw.trim()).id }.getOrDefault(timeProvider.zoneId().id)

    private fun sanitizePackageName(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > 160) return null
        if (!PACKAGE_NAME_REGEX.matches(trimmed)) return null
        return trimmed
    }

    private fun sanitizeShortText(raw: String, maxChars: Int): String =
        sanitizeMultilineText(raw, maxChars, allowNewlines = false)

    private fun sanitizeMultilineText(raw: String, maxChars: Int, allowNewlines: Boolean): String {
        val normalized = raw.replace("\r\n", "\n").replace('\r', '\n')
        val filtered = buildString(normalized.length.coerceAtMost(maxChars)) {
            for (ch in normalized) {
                when {
                    ch == '\n' && allowNewlines -> append(ch)
                    ch.code < 0x20 || ch.code == 0x7F -> if (ch == '\t') append(' ')
                    else -> append(ch)
                }
                if (length >= maxChars) break
            }
        }.trim()
        return neutralizeLeadingFormulaTrigger(filtered).take(maxChars)
    }

    private fun neutralizeLeadingFormulaTrigger(value: String): String {
        if (value.isEmpty()) return value
        return if (value[0] == '=' || value[0] == '+' || value[0] == '-' || value[0] == '@') {
            "'$value"
        } else {
            value
        }
    }

    private data class ParsedSleepSession(
        val originalId: Long,
        val entity: SleepSessionEntity,
    )

    private data class ParsedBackupPayload(
        val sleepSessions: List<ParsedSleepSession>,
        val dailyUsage: List<DailyUsageEntity>,
        val hourlyUsage: List<HourlyUsageEntity>,
        val appUsage: List<AppUsageEntity>,
        val personalNotes: List<PersonalNoteEntity>,
        val appLimits: List<AppLimitEntity>,
        val rejectedCount: Int,
    )

    companion object {
        const val CURRENT_FORMAT_VERSION = 1
        const val EXPECTED_APP_ID = "com.daylight.app"
        const val MAX_BACKUP_BYTES = 10 * 1024 * 1024
        const val MAX_ENTRIES_PER_SECTION = 50_000
        const val MAX_SLEEP_MINUTES = 24 * 60
        const val MAX_DAILY_MINUTES = 24 * 60
        const val MAX_NOTE_TITLE_CHARS = 80
        const val MAX_NOTE_CONTENT_CHARS = 500
        private val EXPECTED_SECTIONS = listOf(
            "sleepSessions",
            "dailyUsage",
            "hourlyUsage",
            "appUsage",
            "personalNotes",
            "appLimits",
        )
        private val VALID_SESSION_TYPES = setOf("PRIMARY_SLEEP", "NAP")
        private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z0-9._-]+$")
    }
}
