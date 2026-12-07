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

@Database(
    entities = [
        SessionLogEntity::class,
        ExerciseLogEntity::class,
        ExerciseLevelEntity::class,
        WalkLogEntity::class,
        WeekPlanEntity::class,
        SettingsEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun workoutDao(): WorkoutDao
    abstract fun settingsDao(): SettingsDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "habit.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
