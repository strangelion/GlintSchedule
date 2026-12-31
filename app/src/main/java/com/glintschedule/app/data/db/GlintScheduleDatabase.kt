package com.glintschedule.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.glintschedule.app.model.PostClassActionConfig
import com.glintschedule.app.model.PreClassActionConfig
import com.glintschedule.app.util.WeekMaskUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Database(
    entities = [
        SemesterConfigEntity::class,
        SectionTimeEntity::class,
        CourseEntity::class,
        CourseSessionEntity::class,
        CourseTaskEntity::class,
        CourseExceptionEntity::class,
        DaySwapEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class GlintScheduleDatabase : RoomDatabase() {
    abstract fun semesterConfigDao(): SemesterConfigDao
    abstract fun sectionTimeDao(): SectionTimeDao
    abstract fun courseDao(): CourseDao
    abstract fun courseTaskDao(): CourseTaskDao
    abstract fun courseExceptionDao(): CourseExceptionDao
    abstract fun daySwapDao(): DaySwapDao

    companion object {
        @Volatile
        private var INSTANCE: GlintScheduleDatabase? = null

        private val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

        fun defaultSectionTimes(): List<SectionTimeEntity> = listOf(
            SectionTimeEntity(1, 8 * 60 + 0, 8 * 60 + 45),
            SectionTimeEntity(2, 8 * 60 + 55, 9 * 60 + 40),
            SectionTimeEntity(3, 10 * 60 + 0, 10 * 60 + 45),
            SectionTimeEntity(4, 10 * 60 + 55, 11 * 60 + 40),
            SectionTimeEntity(5, 14 * 60 + 0, 14 * 60 + 45),
            SectionTimeEntity(6, 14 * 60 + 55, 15 * 60 + 40),
            SectionTimeEntity(7, 16 * 60 + 0, 16 * 60 + 45),
            SectionTimeEntity(8, 16 * 60 + 55, 17 * 60 + 40),
            SectionTimeEntity(9, 19 * 60 + 0, 19 * 60 + 45),
            SectionTimeEntity(10, 19 * 60 + 55, 20 * 60 + 40),
            SectionTimeEntity(11, 20 * 60 + 50, 21 * 60 + 35),
            SectionTimeEntity(12, 21 * 60 + 45, 22 * 60 + 30)
        )

        fun defaultSemesterConfig(): SemesterConfigEntity = SemesterConfigEntity(
            id = 1,
            semesterName = "当前学期",
            startDateEpochDay = WeekMaskUtils.currentMondayEpochDay(),
            totalWeeks = 20,
            showWeekends = true,
            showOngoingNotification = true,
            defaultPreClassLeadMinutes = 15,
            defaultPostClassDelayMinutes = 0,
            defaultPreActionsJson = json.encodeToString(PreClassActionConfig()),
            defaultPostActionsJson = json.encodeToString(PostClassActionConfig())
        )

        fun getInstance(context: Context): GlintScheduleDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE course_tasks ADD COLUMN photoPath TEXT")
                db.execSQL("ALTER TABLE course_tasks ADD COLUMN remindBeforeNextClass INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE course_tasks ADD COLUMN customReminderAtMillis INTEGER")
            }
        }

        private fun buildDatabase(context: Context): GlintScheduleDatabase {
            lateinit var db: GlintScheduleDatabase
            db = Room.databaseBuilder(
                context,
                GlintScheduleDatabase::class.java,
                "glint_schedule.db"
            ).addMigrations(MIGRATION_2_3)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .addCallback(object : Callback() {
                override fun onCreate(sqlDb: SupportSQLiteDatabase) {
                    super.onCreate(sqlDb)
                    CoroutineScope(Dispatchers.IO).launch {
                        db.semesterConfigDao().upsert(defaultSemesterConfig())
                        db.sectionTimeDao().upsertAll(defaultSectionTimes())
                    }
                }
            }).build()
            return db
        }
    }
}
