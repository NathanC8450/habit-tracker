package com.nathancameron.habit.data

import android.content.Context
import androidx.room.Room
import androidx.room.util.TableInfo
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.nathancameron.habit.data.db.AppDatabase
import com.nathancameron.habit.data.db.MIGRATION_1_2
import com.nathancameron.habit.data.db.MIGRATION_2_3
import com.nathancameron.habit.data.db.MIGRATION_3_4
import com.nathancameron.habit.data.db.MIGRATION_4_5
import com.nathancameron.habit.data.db.MIGRATION_5_6
import com.nathancameron.habit.data.db.MIGRATION_6_7
import com.nathancameron.habit.data.db.MIGRATION_7_8
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Room refuses to open a database whose tables don't match the entities exactly, which would crash
 * the app for anyone upgrading. This builds the tables the hand-written migrations create and
 * compares them, table by table, with what Room itself generates for the current entities.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class MigrationSchemaTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun blankDb(): SupportSQLiteDatabase =
        FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) = Unit
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        ).writableDatabase

    private fun roomDb(): SupportSQLiteDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build().openHelper.writableDatabase

    @Test fun migrations2to4CreateExactlyWhatRoomExpects() {
        val migrated = blankDb()
        MIGRATION_2_3.migrate(migrated)
        MIGRATION_3_4.migrate(migrated)
        val expected = roomDb()
        listOf("habit", "habit_check", "ledger", "reward", "word_day", "check_in", "achievement_unlock", "kv").forEach { table ->
            assertEquals(table, TableInfo.read(expected, table), TableInfo.read(migrated, table))
        }
    }

    @Test fun migration1to2SettingsTableMatches() {
        val migrated = blankDb()
        // v1 session_log, enough for the ALTER in MIGRATION_1_2 to apply.
        migrated.execSQL(
            "CREATE TABLE `session_log` (`id` TEXT NOT NULL, `templateId` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`dateEpochDay` INTEGER NOT NULL, `xp` INTEGER NOT NULL, `multiplier` REAL NOT NULL, `note` TEXT, " +
                "`updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        migrated.execSQL("CREATE INDEX `index_session_log_dateEpochDay` ON `session_log` (`dateEpochDay`)")
        MIGRATION_1_2.migrate(migrated)
        val expected = roomDb()
        listOf("settings", "session_log").forEach { table ->
            assertEquals(table, TableInfo.read(expected, table), TableInfo.read(migrated, table))
        }
    }

    @Test fun migration3to4KeepsExistingHabitsWithDefaults() {
        val db = blankDb()
        MIGRATION_2_3.migrate(db)
        db.execSQL("INSERT INTO habit (id, name, emoji, tier, sortOrder, updatedAt) VALUES ('h1', 'Teeth', 'x', 'LIGHT', 0, 0)")
        MIGRATION_3_4.migrate(db)
        db.query("SELECT perWeek, target, reminderMinute FROM habit WHERE id = 'h1'").use { c ->
            c.moveToFirst()
            assertEquals(7, c.getInt(0))
            assertEquals(1, c.getInt(1))
            assertEquals(true, c.isNull(2))
        }
    }

    @Test fun migration4to6AddsFormScoreThenOutcomeColumns() {
        val db = blankDb()
        db.execSQL(
            "CREATE TABLE `session_log` (`id` TEXT NOT NULL, `templateId` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                "`dateEpochDay` INTEGER NOT NULL, `xp` INTEGER NOT NULL, `multiplier` REAL NOT NULL, `note` TEXT, " +
                "`updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, `createdAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"
        )
        // exercise_log exactly as v4 had it (Room's own CREATE statement for that version).
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `exercise_log` (`id` TEXT NOT NULL, `sessionId` TEXT NOT NULL, `exerciseId` TEXT NOT NULL, " +
                "`level` INTEGER NOT NULL, `setValues` TEXT NOT NULL, `effort` TEXT NOT NULL, `jointPain` INTEGER NOT NULL, " +
                "`countsForProgression` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`), " +
                "FOREIGN KEY(`sessionId`) REFERENCES `session_log`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_exercise_log_sessionId` ON `exercise_log` (`sessionId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_exercise_log_exerciseId_level` ON `exercise_log` (`exerciseId`, `level`)")
        db.execSQL("INSERT INTO session_log (id, templateId, kind, dateEpochDay, xp, multiplier, updatedAt) VALUES ('s', 'main_a', 'MAIN', 1, 100, 1.0, 0)")
        db.execSQL("INSERT INTO exercise_log (id, sessionId, exerciseId, level, setValues, effort, jointPain, countsForProgression, updatedAt) VALUES ('e', 's', 'push_up', 2, '8,8,8', 'GOOD', 0, 1, 0)")
        MIGRATION_4_5.migrate(db)
        MIGRATION_5_6.migrate(db)
        MIGRATION_6_7.migrate(db)
        MIGRATION_7_8.migrate(db)
        assertEquals(TableInfo.read(roomDb(), "exercise_log"), TableInfo.read(db, "exercise_log"))
        db.query("SELECT formScore, setValues, status, weightKg, customName, setWeights FROM exercise_log WHERE id = 'e'").use { c ->
            c.moveToFirst()
            assertEquals(true, c.isNull(0))
            assertEquals("8,8,8", c.getString(1))
            assertEquals("DONE", c.getString(2)) // old logs count as done
            assertEquals(true, c.isNull(3))
            assertEquals(true, c.isNull(4))
            assertEquals(true, c.isNull(5)) // no per-set weights on old logs
        }
    }
}
