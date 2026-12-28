package com.neuroplanner.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Task::class, Subtask::class, Tag::class, TaskTagCrossRef::class,
        Attachment::class, Reminder::class, Note::class],
    version = 6,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): PlannerDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "neuro-planner.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()

        /** v2: recurring tasks. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN recurrence TEXT")
            }
        }

        /** v3: attachments can belong to a subtask. SQLite can't add a foreign key in place, so rebuild the table. */
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `attachments_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`taskId` INTEGER NOT NULL, `storedName` TEXT NOT NULL, `displayName` TEXT NOT NULL, " +
                        "`mimeType` TEXT NOT NULL, `sizeBytes` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, " +
                        "`subtaskId` INTEGER, " +
                        "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`subtaskId`) REFERENCES `subtasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "INSERT INTO `attachments_new` (`id`, `taskId`, `storedName`, `displayName`, `mimeType`, `sizeBytes`, `addedAt`) " +
                        "SELECT `id`, `taskId`, `storedName`, `displayName`, `mimeType`, `sizeBytes`, `addedAt` FROM `attachments`"
                )
                db.execSQL("DROP TABLE `attachments`")
                db.execSQL("ALTER TABLE `attachments_new` RENAME TO `attachments`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_taskId` ON `attachments` (`taskId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_attachments_subtaskId` ON `attachments` (`subtaskId`)")
            }
        }

        /** v4: recurring subtasks. */
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subtasks ADD COLUMN recurrence TEXT")
            }
        }

        /** v5: optional time on subtask deadlines. */
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subtasks ADD COLUMN deadlineMinutes INTEGER")
            }
        }

        /** v6: reminders can belong to a subtask (rebuild to add the foreign key). */
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reminders_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`taskId` INTEGER NOT NULL, `minutesBefore` INTEGER NOT NULL, `subtaskId` INTEGER, " +
                        "FOREIGN KEY(`taskId`) REFERENCES `tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`subtaskId`) REFERENCES `subtasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "INSERT INTO `reminders_new` (`id`, `taskId`, `minutesBefore`) " +
                        "SELECT `id`, `taskId`, `minutesBefore` FROM `reminders`"
                )
                db.execSQL("DROP TABLE `reminders`")
                db.execSQL("ALTER TABLE `reminders_new` RENAME TO `reminders`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_taskId` ON `reminders` (`taskId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_subtaskId` ON `reminders` (`subtaskId`)")
            }
        }
    }
}
