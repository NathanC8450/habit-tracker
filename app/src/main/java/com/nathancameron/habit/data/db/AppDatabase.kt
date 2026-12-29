package com.nathancameron.habit.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class Converters {
    @TypeConverter
    fun intListToString(values: List<Int>): String = values.joinToString(",")

    @TypeConverter
    fun stringToIntList(raw: String): List<Int> =
        if (raw.isBlank()) emptyList() else raw.split(",").map { it.trim().toInt() }
}

/** v1 → v2: session_log.createdAt (for replay ordering) and the settings table. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `session_log` ADD COLUMN `createdAt` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `session_log` SET `createdAt` = `updatedAt`")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `settings` (`id` INTEGER NOT NULL, `reminderMinuteOfDay` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

/** v2 → v3: the game tables. Written to match exactly what Room generates for GameEntities.kt. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `habit` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `emoji` TEXT NOT NULL, " +
                "`tier` TEXT NOT NULL, `sortOrder` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, " +
                "PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `habit_check` (`id` TEXT NOT NULL, `habitId` TEXT NOT NULL, " +
                "`dateEpochDay` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_habit_check_habitId_dateEpochDay` ON `habit_check` (`habitId`, `dateEpochDay`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `ledger` (`id` TEXT NOT NULL, `dateEpochDay` INTEGER NOT NULL, " +
                "`source` TEXT NOT NULL, `sourceId` TEXT, `xp` INTEGER NOT NULL, `coins` INTEGER NOT NULL, `note` TEXT, " +
                "`createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_sourceId` ON `ledger` (`sourceId`)")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `reward` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `emoji` TEXT NOT NULL, " +
                "`cost` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `deletedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `word_day` (`dateEpochDay` INTEGER NOT NULL, `guesses` TEXT NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `check_in` (`dateEpochDay` INTEGER NOT NULL, `mood` INTEGER NOT NULL, " +
                "`text` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`dateEpochDay`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `achievement_unlock` (`achievementId` TEXT NOT NULL, `unlockedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`achievementId`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `kv` (`key` TEXT NOT NULL, `value` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`key`))"
        )
    }
}

/** v3 → v4: flexible habits (N days a week, count targets, per-habit reminders). */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `habit` ADD COLUMN `perWeek` INTEGER NOT NULL DEFAULT 7")
        db.execSQL("ALTER TABLE `habit` ADD COLUMN `target` INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE `habit` ADD COLUMN `reminderMinute` INTEGER")
    }
}

/** v4 → v5: camera form score on each logged exercise. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `formScore` INTEGER")
    }
}

/** v6: per-exercise outcome, weight used and custom exercises. Existing rows become "done". */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'DONE'")
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `skipReason` TEXT")
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `weightKg` REAL")
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `customName` TEXT")
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `customGroup` TEXT")
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `customMeasure` TEXT")
    }
}

/** v7: weight per set. Older rows keep their single weightKg. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `setWeights` TEXT")
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `pain` INTEGER")
        db.execSQL("ALTER TABLE `exercise_log` ADD COLUMN `setTypes` TEXT")
    }
}

/** Per-set weights as stored text: "8,8,10", with an empty slot for a set without weight. */
object SetWeights {
    fun encode(weights: List<Double?>): String? =
        if (weights.all { it == null }) null else weights.joinToString(",") { it?.let { w -> if (w % 1.0 == 0.0) w.toInt().toString() else w.toString() } ?: "" }

    fun decode(raw: String?, sets: Int, fallback: Double?): List<Double?> =
        raw?.split(",")?.map { it.trim().toDoubleOrNull() } ?: List(sets) { fallback }
}

@Database(
    entities = [
        SessionLogEntity::class,
        ExerciseLogEntity::class,
        ExerciseLevelEntity::class,
        WalkLogEntity::class,
        WeekPlanEntity::class,
        SettingsEntity::class,
        HabitEntity::class,
        HabitCheckEntity::class,
        LedgerEntity::class,
        RewardEntity::class,
        WordDayEntity::class,
        CheckInEntity::class,
        AchievementUnlockEntity::class,
        KvEntity::class,
    ],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
    abstract fun settingsDao(): SettingsDao
    abstract fun gameDao(): GameDao

    companion object {
        const val VERSION = 8

        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "habit.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()
    }
}
