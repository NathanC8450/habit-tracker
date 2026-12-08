package com.nathancameron.habit.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BackupFormatTest {
    private fun header(version: Int, magic: String = "SQLite format 3\u0000"): ByteArray {
        val h = ByteArray(100)
        magic.toByteArray(Charsets.US_ASCII).copyInto(h)
        h[60] = (version ushr 24).toByte(); h[61] = (version ushr 16).toByte(); h[62] = (version ushr 8).toByte(); h[63] = version.toByte()
        return h
    }

    @Test fun acceptsSameOrOlderVersions() {
        assertNull(BackupFormat.problemWith(header(4), 4))
        assertNull(BackupFormat.problemWith(header(2), 4))
        assertEquals(300, BackupFormat.userVersion(header(300)))
    }

    @Test fun rejectsNewerJunkAndTruncatedFiles() {
        assertNotNull(BackupFormat.problemWith(header(5), 4))
        assertNotNull(BackupFormat.problemWith(header(0), 4))
        assertNotNull(BackupFormat.problemWith(header(4, "PK\u0003\u0004 not sqlite!!"), 4))
        assertNotNull(BackupFormat.problemWith(ByteArray(20), 4))
    }

    @Test fun csvEscapesLikeSpreadsheetsExpect() {
        assertEquals("a,b,", BackupFormat.csvRow(listOf("a", "b", null)))
        assertEquals("\"Walk, then gym\",\"said \"\"hi\"\"\",\"two\nlines\"", BackupFormat.csvRow(listOf("Walk, then gym", "said \"hi\"", "two\nlines")))
        assertEquals("date,mood\r\n2026-12-08,4\r\n", BackupFormat.csv(listOf("date", "mood"), listOf(listOf("2026-12-08", 4))))
    }
}
