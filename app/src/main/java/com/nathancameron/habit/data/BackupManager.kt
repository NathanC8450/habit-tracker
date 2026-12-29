package com.nathancameron.habit.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.nathancameron.habit.data.db.AppDatabase
import com.nathancameron.habit.domain.BackupFormat
import com.nathancameron.habit.domain.game.Achievements
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Whole-database backup/restore plus a CSV export, through files the user picks (Drive, Downloads…).
 * A backup is just the SQLite file, so restoring an older one runs the normal Room migrations.
 */
class BackupManager(
    private val context: Context,
    private val database: AppDatabase,
    private val workout: WorkoutRepository,
    private val game: GameRepository,
) {
    private val dbFile: File get() = context.getDatabasePath(DB_NAME)

    suspend fun backupTo(uri: Uri) = withContext(Dispatchers.IO) {
        // Fold the write-ahead log into the main file so the copy is complete and consistent.
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(TRUNCATE)").use { it.moveToFirst() }
        context.contentResolver.openOutputStream(uri, "w")!!.use { out -> dbFile.inputStream().use { it.copyTo(out) } }
    }

    /** Validates the file, swaps it in and restarts the app. Returns an error message if it can't. */
    suspend fun restoreFrom(uri: Uri): String? = withContext(Dispatchers.IO) {
        val header = ByteArray(100)
        var read = 0
        context.contentResolver.openInputStream(uri)?.use { input ->
            // InputStream.readNBytes is API 33+; a plain loop works on every Android version.
            while (read < header.size) {
                val n = input.read(header, read, header.size - read)
                if (n < 0) break
                read += n
            }
        }
        BackupFormat.problemWith(header.copyOf(read), AppDatabase.VERSION)?.let { return@withContext it }

        val staged = File(context.cacheDir, "restore.db")
        context.contentResolver.openInputStream(uri)!!.use { input -> staged.outputStream().use { input.copyTo(it) } }
        database.close()
        listOf("", "-wal", "-shm").forEach { File(dbFile.path + it).delete() }
        staged.copyTo(dbFile, overwrite = true)
        staged.delete()
        restartApp()
        null
    }

    suspend fun exportCsvTo(uri: Uri) = withContext(Dispatchers.IO) {
        val sessions = workout.sessionDetails()
        val habits = game.habits()
        val habitNames = habits.associate { it.id to it.name }
        val walks = workout.activities().filter { it.type == com.nathancameron.habit.domain.game.ActivityType.DOG_WALK }
        val unlocked = game.unlockTimes()
        val files = mapOf(
            "workouts.csv" to BackupFormat.csv(
                listOf("date", "session", "kind", "xp", "exercise", "level", "sets", "effort", "joint_pain", "status", "skip_reason", "weight_kg"),
                sessions.flatMap { d ->
                    d.exercises.map { e ->
                        listOf(d.session.date, d.session.templateId, d.session.kind, d.session.xp, e.displayName, e.level,
                            e.setValues.joinToString(" "), e.effort, e.jointPain, e.status, e.skipReason ?: "", e.weightKg ?: "")
                    }.ifEmpty { listOf(listOf(d.session.date, d.session.templateId, d.session.kind, d.session.xp, "", "", "", "", "", "", "", "")) }
                },
            ),
            "walks.csv" to BackupFormat.csv(listOf("date"), walks.map { listOf(it.date) }),
            "habits.csv" to BackupFormat.csv(
                listOf("name", "emoji", "tier", "per_week", "target", "reminder"),
                habits.map { listOf(it.name, it.emoji, it.tier, it.perWeek, it.target, it.reminderMinute?.let { m -> "%02d:%02d".format(m / 60, m % 60) }) },
            ),
            "habit_checks.csv" to BackupFormat.csv(
                listOf("date", "habit"),
                game.checks().sortedBy { it.date }.map { listOf(it.date, habitNames[it.habitId] ?: it.habitId) },
            ),
            "xp_and_coins.csv" to BackupFormat.csv(
                listOf("date", "source", "xp", "coins", "note"),
                game.ledger().sortedBy { it.date }.map { listOf(it.date, it.source, it.xp, it.coins, it.note) },
            ),
            "check_ins.csv" to BackupFormat.csv(
                listOf("date", "mood_1_to_5", "what_i_did"),
                game.checkIns().sortedBy { it.date }.map { listOf(it.date, it.mood, it.text) },
            ),
            "achievements.csv" to BackupFormat.csv(
                listOf("achievement", "unlocked_at"),
                Achievements.all.filter { it.id in unlocked }.map { listOf(it.name, java.time.Instant.ofEpochMilli(unlocked.getValue(it.id))) },
            ),
        )
        context.contentResolver.openOutputStream(uri, "w")!!.use { out ->
            ZipOutputStream(out).use { zip ->
                files.forEach { (name, content) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
        }
    }

    private fun restartApp() {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)!!
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }

    companion object {
        const val DB_NAME = "habit.db"
    }
}
