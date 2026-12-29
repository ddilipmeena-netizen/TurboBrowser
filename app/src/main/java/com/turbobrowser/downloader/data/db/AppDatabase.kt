package com.turbobrowser.downloader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.turbobrowser.downloader.data.model.BookmarkEntity
import com.turbobrowser.downloader.data.model.DownloadSegmentEntity
import com.turbobrowser.downloader.data.model.DownloadStatus
import com.turbobrowser.downloader.data.model.DownloadTaskEntity
import com.turbobrowser.downloader.data.model.SegmentStatus
import com.turbobrowser.downloader.data.model.SpeedDialEntity

class Converters {
    @TypeConverter
    fun fromDownloadStatus(value: DownloadStatus): String = value.name

    @TypeConverter
    fun toDownloadStatus(value: String): DownloadStatus =
        runCatching { DownloadStatus.valueOf(value) }.getOrDefault(DownloadStatus.FAILED)

    @TypeConverter
    fun fromSegmentStatus(value: SegmentStatus): String = value.name

    @TypeConverter
    fun toSegmentStatus(value: String): SegmentStatus =
        runCatching { SegmentStatus.valueOf(value) }.getOrDefault(SegmentStatus.PENDING)
}

@Database(
    entities = [
        DownloadTaskEntity::class,
        DownloadSegmentEntity::class,
        BookmarkEntity::class,
        SpeedDialEntity::class
    ],
    version = 2,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun speedDialDao(): SpeedDialDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `speed_dial_items` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `title` TEXT NOT NULL,
                        `url` TEXT NOT NULL,
                        `colorHex` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "turbo_browser.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

