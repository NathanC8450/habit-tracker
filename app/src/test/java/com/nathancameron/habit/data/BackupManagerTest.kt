package com.nathancameron.habit.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.nathancameron.habit.data.db.AppDatabase
import com.nathancameron.habit.domain.BackupFormat
import com.nathancameron.habit.domain.GameService
import com.nathancameron.habit.domain.game.Tier
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

/** Real Room database on disk → backup file and CSV zip, checked from the outside. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class BackupManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun backupIsAValidDatabaseWithTheDataAndExportHasAllSheets() = runBlocking {
        val db = AppDatabase.create(context)
        val workout = LocalWorkoutRepository(db)
        val game = LocalGameRepository(db)
        val service = GameService(game, workout)
        service.saveHabit(null, "Brush teeth, before bed", "🪥", Tier.LIGHT)
        service.checkHabit(game.habits().single().id)
        service.saveCheckIn(4, "Arm day \"pump\"")
        val backup = BackupManager(context, db, workout, game)

        val backupFile = File(context.cacheDir, "b.db")
        backup.backupTo(Uri.fromFile(backupFile))
        val header = backupFile.readBytes().copyOf(100)
        assertNull(BackupFormat.problemWith(header, AppDatabase.VERSION))
        assertEquals(AppDatabase.VERSION, BackupFormat.userVersion(header))
        SQLiteDatabase.openDatabase(backupFile.path, null, SQLiteDatabase.OPEN_READONLY).use { copy ->
            copy.rawQuery("SELECT name FROM habit", null).use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("Brush teeth, before bed", c.getString(0))
            }
            copy.rawQuery("SELECT COUNT(*) FROM ledger", null).use { c -> c.moveToFirst(); assertEquals(2, c.getInt(0)) }
        }

        val zipFile = File(context.cacheDir, "e.zip")
        backup.exportCsvTo(Uri.fromFile(zipFile))
        ZipFile(zipFile).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertEquals(
                setOf("workouts.csv", "walks.csv", "habits.csv", "habit_checks.csv", "xp_and_coins.csv", "check_ins.csv", "achievements.csv"),
                names,
            )
            val habits = zip.getInputStream(zip.getEntry("habits.csv")).readBytes().toString(Charsets.UTF_8)
            assertTrue(habits.contains("\"Brush teeth, before bed\""))
            val checkIns = zip.getInputStream(zip.getEntry("check_ins.csv")).readBytes().toString(Charsets.UTF_8)
            assertTrue(checkIns.contains("\"Arm day \"\"pump\"\"\""))
        }
        db.close()
    }
}
