package com.nathancameron.habit.domain

/** Pure helpers for backup files and CSV export, kept free of Android so they're unit-tested. */
object BackupFormat {
    private val SQLITE_MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

    /**
     * Checks the first 100 bytes of a file before we let it replace the database. Returns an error
     * message, or null if it's a SQLite file from this app's schema era that Room can open/migrate.
     * SQLite keeps PRAGMA user_version (Room's schema version) big-endian at offset 60.
     */
    fun problemWith(header: ByteArray, currentVersion: Int): String? {
        if (header.size < 100) return "That file is too small to be a backup."
        if (!header.copyOfRange(0, 16).contentEquals(SQLITE_MAGIC)) return "That isn't a Habit backup file."
        val version = userVersion(header)
        if (version < 1) return "That database isn't from this app."
        if (version > currentVersion) return "That backup is from a newer version of the app. Update the app first."
        return null
    }

    fun userVersion(header: ByteArray): Int =
        ((header[60].toInt() and 0xFF) shl 24) or ((header[61].toInt() and 0xFF) shl 16) or
            ((header[62].toInt() and 0xFF) shl 8) or (header[63].toInt() and 0xFF)

    /** RFC 4180 CSV: quote fields containing commas, quotes or newlines; double any quotes. */
    fun csvRow(values: List<Any?>): String = values.joinToString(",") { v ->
        val s = v?.toString() ?: ""
        if (s.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    fun csv(header: List<String>, rows: List<List<Any?>>): String =
        (listOf(csvRow(header)) + rows.map(::csvRow)).joinToString("\r\n", postfix = "\r\n")
}
