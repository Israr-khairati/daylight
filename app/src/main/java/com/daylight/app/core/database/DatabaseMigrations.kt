package com.daylight.app.core.database

import androidx.room.migration.Migration

/**
 * Central registry for safe, deterministic Room schema migrations.
 * Schema v1 is the initial baseline; future schema changes append explicit
 * Migration(from, to) definitions here without destructive fallback.
 */
object DatabaseMigrations {
    val ALL_MIGRATIONS: Array<Migration> = emptyArray()
}
