package com.yagay.common.androidx

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** Explicit, contiguous schema migrations for a caller-owned Room database.
 * No destructive fallback; Room owns transactions. The app supplies actual SQL. */
object YRoomMigrations {
    fun path(from: Int, target: Int, steps: Map<Int, (SupportSQLiteDatabase) -> Unit>): Array<Migration> {
        require(from >= 1 && target >= from && target - from <= 128)
        return (from until target).map<Int, Migration> { start ->
            val step = requireNotNull(steps[start]) { "Missing migration $start" }
            object : Migration(start, start + 1) {
                override fun migrate(db: SupportSQLiteDatabase) = step(db)
            }
        }.toTypedArray()
    }
}
