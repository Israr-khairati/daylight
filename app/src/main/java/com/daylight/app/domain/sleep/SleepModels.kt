package com.daylight.app.domain.sleep

enum class SleepSessionType(val storageValue: String) {
    PRIMARY_SLEEP("PRIMARY_SLEEP"),
    NAP("NAP"),
    ;

    companion object {
        fun fromStorage(value: String): SleepSessionType =
            entries.firstOrNull { it.storageValue == value } ?: PRIMARY_SLEEP
    }
}

enum class DataCompleteness(val storageValue: String) {
    COMPLETE("COMPLETE"),
    PARTIAL("PARTIAL"),
    INTERRUPTED("INTERRUPTED"),
    INSUFFICIENT_HISTORY("INSUFFICIENT_HISTORY"),
    ;

    companion object {
        fun fromStorage(value: String): DataCompleteness =
            entries.firstOrNull { it.storageValue == value } ?: PARTIAL
    }
}

/**
 * Deterministic initial detection configuration per PRD Section 6.2.3 & confirmed refinements.
 * Consumed by the Phase 3 sleep reconstruction engine.
 */
data class SleepDetectionConfig(
    val minCandidateMinutes: Int = 180,
    val maxCandidateMinutes: Int = 840,
    val preferredWindowStartHour: Int = 19,
    val preferredWindowEndHour: Int = 12,
    val briefTransientWakeMaxSeconds: Int = 30,
    val shortInterruptionMaxMinutes: Int = 5,
    val cumulativeInterruptionBudgetMinutes: Int = 10,
    val reconciliationWindowHours: Int = 48,
)
