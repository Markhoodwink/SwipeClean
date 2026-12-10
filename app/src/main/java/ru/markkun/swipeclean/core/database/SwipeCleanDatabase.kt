package ru.markkun.swipeclean.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [MediaIndexEntity::class, MediaTextFtsEntity::class],
    version = 3,
    exportSchema = true,
)
@TypeConverters(MediaConverters::class)
abstract class SwipeCleanDatabase : RoomDatabase() {

    abstract fun mediaIndexDao(): MediaIndexDao

    companion object {
        private const val DATABASE_NAME = "swipeclean.db"

        fun create(context: Context): SwipeCleanDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                SwipeCleanDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(
                    DatabaseMigrations.MIGRATION_1_2,
                    DatabaseMigrations.MIGRATION_2_3,
                )
                .build()
        }
    }
}
