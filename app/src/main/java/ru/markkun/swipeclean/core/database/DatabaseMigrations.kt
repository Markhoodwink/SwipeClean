package ru.markkun.swipeclean.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {

    val MIGRATION_1_2: Migration = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE media_index ADD COLUMN mlAnalyzedAt INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE media_index ADD COLUMN isDocumentLike INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE media_index ADD COLUMN junkScore INTEGER NOT NULL DEFAULT 0")
        }
    }
}
