package com.daylight.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Central registry for safe, deterministic Room schema migrations.
 * Future schema changes append explicit Migration(from, to) definitions
 * here without destructive fallback.
 */
object DatabaseMigrations {
    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `battery_samples` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `timestamp` INTEGER NOT NULL,
                    `levelPercent` INTEGER NOT NULL,
                    `isCharging` INTEGER,
                    `source` TEXT NOT NULL
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS `index_battery_samples_timestamp` ON `battery_samples` (`timestamp`)",
            )
        }
    }

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `sleep_sessions` ADD COLUMN `timelineSegments` TEXT NOT NULL DEFAULT ''",
            )
        }
    }

    val MIGRATION_3_4: Migration = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `sleep_sessions` ADD COLUMN `lastPreSleepAppPackage` TEXT",
            )
            db.execSQL(
                "ALTER TABLE `sleep_sessions` ADD COLUMN `firstPostWakeAppPackage` TEXT",
            )
            db.execSQL(
                "ALTER TABLE `sleep_sessions` ADD COLUMN `morningPickupDelayMinutes` INTEGER",
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `app_limits` (
                    `packageName` TEXT NOT NULL,
                    `dailyLimitMinutes` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`packageName`)
                )
                """.trimIndent(),
            )
        }
    }

    val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
