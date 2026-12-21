package com.nathancameron.habit.data.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.roundToInt

/**
 * Health Connect: Android's on-device health store. Samsung Health, Google Health / Fitbit and
 * the Pixel itself write into it, so one connection reads them all. Nothing leaves the phone.
 *
 * We read weight, height and today's steps, and write finished workouts so they show up in
 * those apps too. Every call fails soft: no Health Connect, or no permission, just means null.
 */
class HealthData(private val context: Context) {

    enum class Status { READY, NEEDS_INSTALL, UNAVAILABLE }

    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(HeightRecord::class),
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
    )

    fun status(): Status = when (runCatching { HealthConnectClient.getSdkStatus(context, PROVIDER) }.getOrNull()) {
        HealthConnectClient.SDK_AVAILABLE -> Status.READY
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Status.NEEDS_INSTALL
        else -> Status.UNAVAILABLE
    }

    private val client: HealthConnectClient? by lazy {
        if (status() == Status.READY) runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull() else null
    }

    suspend fun granted(): Set<String> =
        client?.let { runCatching { it.permissionController.getGrantedPermissions() }.getOrNull() } ?: emptySet()

    suspend fun isConnected(): Boolean = granted().isNotEmpty()

    /** Latest height (cm) and weight (kg) from any app, looking back two years. */
    suspend fun latestBody(): Pair<Int?, Double?> {
        val c = client ?: return null to null
        val since = TimeRangeFilter.after(Instant.now().minusSeconds(2L * 365 * 24 * 3600))
        val weight = runCatching {
            c.readRecords(ReadRecordsRequest(WeightRecord::class, since, ascendingOrder = false, pageSize = 1))
                .records.firstOrNull()?.weight?.inKilograms
        }.getOrNull()
        val height = runCatching {
            c.readRecords(ReadRecordsRequest(HeightRecord::class, since, ascendingOrder = false, pageSize = 1))
                .records.firstOrNull()?.height?.inMeters
        }.getOrNull()
        return height?.let { (it * 100).roundToInt() } to weight?.let { Math.round(it * 10) / 10.0 }
    }

    /** Steps so far today, merged across apps and devices by Health Connect. */
    suspend fun stepsToday(zone: ZoneId = ZoneId.systemDefault()): Long? {
        val c = client ?: return null
        val start = LocalDate.now(zone).atStartOfDay(zone).toInstant()
        return runCatching {
            c.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(start, Instant.now())))[StepsRecord.COUNT_TOTAL]
        }.getOrNull()
    }

    /** Saves a finished strength workout. Returns false if not allowed or not available. */
    suspend fun writeWorkout(title: String, start: Instant, end: Instant): Boolean {
        val c = client ?: return false
        if (HealthPermission.getWritePermission(ExerciseSessionRecord::class) !in granted()) return false
        val offset: ZoneOffset = ZoneId.systemDefault().rules.getOffset(start)
        return runCatching {
            c.insertRecords(
                listOf(
                    ExerciseSessionRecord(
                        startTime = start, startZoneOffset = offset,
                        endTime = end, endZoneOffset = offset,
                        exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
                        title = title,
                        metadata = Metadata.manualEntry(),
                    ),
                ),
            )
            true
        }.getOrDefault(false)
    }

    /** Play Store page for Health Connect (Android 13 and older, or when it needs an update). */
    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW).apply {
        setPackage("com.android.vending")
        data = Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding")
        putExtra("overlay", true)
        putExtra("callerId", context.packageName)
    }

    /** Health Connect's own screen for this app's permissions and data. */
    fun manageIntent(): Intent = HealthConnectClient.getHealthConnectManageDataIntent(context)

    companion object {
        const val PROVIDER = "com.google.android.apps.healthdata"
    }
}
