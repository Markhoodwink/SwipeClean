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

    val MIGRATION_2_3: Migration = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE media_index ADD COLUMN recognizedText TEXT DEFAULT NULL")
            db.execSQL(
                "UPDATE media_index " +
                    "SET recognizedText = '' " +
                    "WHERE mlAnalyzedAt IS NOT NULL " +
                    "AND textCharCount = 0 " +
                    "AND isDocumentLike = 0 " +
                    "AND category != 'STUDY_TEXT' " +
                    "AND category != 'SCREENSHOT'",
            )
            db.execSQL(
                "CREATE VIRTUAL TABLE IF NOT EXISTS `media_text_fts` USING FTS4(" +
                    "`recognizedText` TEXT, `bucketName` TEXT NOT NULL, " +
                    "tokenize=unicode61, content=`media_index`)",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_text_fts_BEFORE_UPDATE " +
                    "BEFORE UPDATE ON `media_index` BEGIN " +
                    "DELETE FROM `media_text_fts` WHERE `docid`=OLD.`rowid`; END",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_text_fts_BEFORE_DELETE " +
                    "BEFORE DELETE ON `media_index` BEGIN " +
                    "DELETE FROM `media_text_fts` WHERE `docid`=OLD.`rowid`; END",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_text_fts_AFTER_UPDATE " +
                    "AFTER UPDATE ON `media_index` BEGIN " +
                    "INSERT INTO `media_text_fts`(`docid`, `recognizedText`, `bucketName`) " +
                    "VALUES (NEW.`rowid`, NEW.`recognizedText`, NEW.`bucketName`); END",
            )
            db.execSQL(
                "CREATE TRIGGER IF NOT EXISTS room_fts_content_sync_media_text_fts_AFTER_INSERT " +
                    "AFTER INSERT ON `media_index` BEGIN " +
                    "INSERT INTO `media_text_fts`(`docid`, `recognizedText`, `bucketName`) " +
                    "VALUES (NEW.`rowid`, NEW.`recognizedText`, NEW.`bucketName`); END",
            )
            db.execSQL("INSERT INTO `media_text_fts`(`media_text_fts`) VALUES('rebuild')")
        }
    }
}
