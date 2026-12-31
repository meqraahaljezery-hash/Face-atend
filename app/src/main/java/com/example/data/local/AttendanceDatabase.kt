package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [StudentEntity::class, AttendanceEntity::class, PeriodEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AttendanceDatabase : RoomDatabase() {
    abstract fun studentDao(): StudentDao
    abstract fun attendanceDao(): AttendanceDao
    abstract fun periodDao(): PeriodDao

    companion object {
        private const val DATABASE_NAME = "aljazaari_attendance.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE attendance ADD COLUMN late_minutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attendance ADD COLUMN session_name TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `periods` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `check_in_hour` INTEGER NOT NULL,
                        `check_in_minute` INTEGER NOT NULL,
                        `check_out_hour` INTEGER NOT NULL,
                        `check_out_minute` INTEGER NOT NULL,
                        `grace_minutes` INTEGER NOT NULL,
                        `sort_order` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("ALTER TABLE attendance ADD COLUMN period_id INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE attendance ADD COLUMN period_name TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE attendance ADD COLUMN check_in_timestamp INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attendance ADD COLUMN check_out_timestamp INTEGER")
                db.execSQL("ALTER TABLE attendance ADD COLUMN worked_minutes INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attendance ADD COLUMN check_in_delay_seconds INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE attendance ADD COLUMN score REAL NOT NULL DEFAULT 100.0")
                db.execSQL("UPDATE attendance SET check_in_timestamp = timestamp WHERE check_in_timestamp = 0")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_attendance_period_id` ON `attendance` (`period_id`)")
                seedDefaultPeriods(db)
            }
        }

        private fun seedDefaultPeriods(db: SupportSQLiteDatabase) {
            db.execSQL(
                "INSERT INTO periods (name, check_in_hour, check_in_minute, check_out_hour, check_out_minute, grace_minutes, sort_order) VALUES ('الفترة الصباحية', 8, 0, 12, 0, 15, 0)"
            )
            db.execSQL(
                "INSERT INTO periods (name, check_in_hour, check_in_minute, check_out_hour, check_out_minute, grace_minutes, sort_order) VALUES ('الفترة المسائية', 16, 0, 20, 0, 15, 1)"
            )
        }

        @Volatile
        private var INSTANCE: AttendanceDatabase? = null

        fun getInstance(context: Context): AttendanceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AttendanceDatabase::class.java,
                    DATABASE_NAME
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            seedDefaultPeriods(db)
                        }
                    })
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
