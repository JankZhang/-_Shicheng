package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TaskListGroupEntity::class,
        TaskListEntity::class,
        TaskSectionEntity::class,
        TaskEntity::class,
        SubtaskEntity::class,
        TagEntity::class,
        TaskReminderEntity::class,
        TaskAttachmentEntity::class,
        SmartListEntity::class,
        KanbanColumnEntity::class,
        TaskTemplateEntity::class,
        CalendarEventEntity::class,
        BusyBlockEntity::class,
        HabitGroupEntity::class,
        HabitEntity::class,
        HabitLogEntity::class,
        HabitFreezeEntity::class,
        CountdownEntity::class,
        CourseEntity::class,
        PeriodTimeEntity::class,
        FocusSessionEntity::class,
        NamedTimerEntity::class,
        NotificationRecordEntity::class,
        ScheduledAlarmEntity::class,
        SearchHistoryEntity::class,
        AchievementLockEntity::class,
        CompletedTaskRecordEntity::class
    ],
    version = 12,
    exportSchema = false
)
abstract class ShichengDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun organizationDao(): OrganizationDao
    abstract fun calendarDao(): CalendarDao
    abstract fun habitDao(): HabitDao
    abstract fun utilityDao(): UtilityDao

    companion object {
        const val DB_NAME = "shicheng_local.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE countdowns ADD COLUMN milestoneMode INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE countdowns ADD COLUMN customMilestoneCount INTEGER")
                db.execSQL("ALTER TABLE countdowns ADD COLUMN customMilestoneAnchorYear INTEGER")
                db.execSQL("ALTER TABLE countdowns ADD COLUMN isTrashed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE countdowns ADD COLUMN trashedAt INTEGER")
                db.execSQL("UPDATE countdowns SET milestoneMode = 1 WHERE showAge = 1")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN customRemindersCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN isTrashed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN trashedAt INTEGER")
                db.execSQL("ALTER TABLE habits ADD COLUMN isTrashed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE habits ADD COLUMN trashedAt INTEGER")
                db.execSQL("ALTER TABLE courses ADD COLUMN isTrashed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE courses ADD COLUMN trashedAt INTEGER")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subtasks ADD COLUMN content TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE subtasks ADD COLUMN priority INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subtasks ADD COLUMN progress INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subtasks ADD COLUMN quadrant INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subtasks ADD COLUMN remindersCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE subtasks ADD COLUMN tagsCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE subtasks ADD COLUMN excludeFromFocusGoal INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subtasks ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subtasks ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE habits ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE notification_records ADD COLUMN route TEXT")
                db.execSQL("ALTER TABLE notification_records ADD COLUMN entityId INTEGER")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE countdowns ADD COLUMN reminderDaysBeforeCsv TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE countdowns SET reminderDaysBeforeCsv = '0' WHERE remindAt9Am = 1")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE courses ADD COLUMN customWeeksCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN purgedAt INTEGER")
                db.execSQL("ALTER TABLE calendar_events ADD COLUMN purgedAt INTEGER")
                db.execSQL("ALTER TABLE habits ADD COLUMN purgedAt INTEGER")
                db.execSQL("ALTER TABLE countdowns ADD COLUMN purgedAt INTEGER")
                db.execSQL("ALTER TABLE courses ADD COLUMN purgedAt INTEGER")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `completed_task_records` (
                        `taskId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `tagsCsv` TEXT NOT NULL DEFAULT '',
                        `createdAt` INTEGER NOT NULL DEFAULT 0,
                        `completedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`taskId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_completed_task_records_completedAt` ON `completed_task_records` (`completedAt`)")
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `completed_task_records` (`taskId`, `title`, `tagsCsv`, `createdAt`, `completedAt`)
                    SELECT `id`, `title`, `tagsCsv`, `createdAt`, `completedAt`
                    FROM `tasks`
                    WHERE `isNote` = 0 AND `completedAt` IS NOT NULL
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE courses ADD COLUMN groupKey TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subtasks ADD COLUMN recurrenceAnchorDate TEXT")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE scheduled_alarms ADD COLUMN channelId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scheduled_alarms ADD COLUMN title TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scheduled_alarms ADD COLUMN body TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE scheduled_alarms ADD COLUMN route TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile
        private var INSTANCE: ShichengDatabase? = null

        fun getInstance(context: Context): ShichengDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ShichengDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12
                    )
                    .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                    .fallbackToDestructiveMigration(dropAllTables = false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
