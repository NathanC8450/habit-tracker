package com.nathancameron.habit.data.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.ExerciseSegment
import com.nathancameron.habit.domain.workout.LoadEntry
import com.nathancameron.habit.domain.workout.OutsideWorkouts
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

    /** One exercise within a workout, for Health Connect's per-exercise segments. */
    data class Segment(val exerciseId: String, val start: Instant, val end: Instant, val reps: Int)

    /**
     * Saves a finished strength workout, with one segment per exercise when timings are known
     * (Health Connect then shows "Squat 3 × 10" and so on). If the segments are refused, the
     * workout is saved without them. Returns false if not allowed or not available.
     */
    suspend fun writeWorkout(title: String, start: Instant, end: Instant, segments: List<Segment> = emptyList()): Boolean {
        val c = client ?: return false
        if (HealthPermission.getWritePermission(ExerciseSessionRecord::class) !in granted()) return false
        val offset: ZoneOffset = ZoneId.systemDefault().rules.getOffset(start)
        fun record(withSegments: Boolean) = ExerciseSessionRecord(
            startTime = start, startZoneOffset = offset,
            endTime = end, endZoneOffset = offset,
            exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
            title = title,
            metadata = Metadata.manualEntry(),
            segments = if (withSegments) toSegments(segments, start, end) else emptyList(),
        )
        return runCatching { c.insertRecords(listOf(record(true))); true }.getOrNull()
            ?: runCatching { c.insertRecords(listOf(record(false))); true }.getOrDefault(false)
    }

    private fun toSegments(segments: List<Segment>, start: Instant, end: Instant): List<ExerciseSegment> {
        var cursor = start
        return segments.sortedBy { it.start }.mapNotNull { s ->
            val from = maxOf(s.start, cursor)
            val to = minOf(s.end, end)
            if (!to.isAfter(from)) return@mapNotNull null
            cursor = to
            ExerciseSegment(startTime = from, endTime = to, segmentType = SEGMENT_TYPES[s.exerciseId] ?: ExerciseSegment.EXERCISE_SEGMENT_TYPE_OTHER_WORKOUT, repetitions = s.reps)
        }
    }

    private var outsideCache: Pair<Long, List<LoadEntry>>? = null

    /**
     * Workouts other apps saved in the last three days (runs, rides, swims...), as recovery load.
     * Our own workouts are skipped, since they're already in the log. Cached for five minutes.
     */
    suspend fun outsideLoad(zone: ZoneId = ZoneId.systemDefault()): List<LoadEntry> {
        outsideCache?.let { (at, v) -> if (System.currentTimeMillis() - at < 5 * 60_000) return v }
        val c = client ?: return emptyList()
        if (HealthPermission.getReadPermission(ExerciseSessionRecord::class) !in granted()) return emptyList()
        val since = LocalDate.now(zone).minusDays(3).atStartOfDay(zone).toInstant()
        val records = runCatching {
            c.readRecords(ReadRecordsRequest(ExerciseSessionRecord::class, TimeRangeFilter.after(since))).records
        }.getOrNull() ?: return emptyList()
        val load = records.filter { it.metadata.dataOrigin.packageName != context.packageName }.flatMap { r ->
            val kind = OUTSIDE_KINDS[r.exerciseType] ?: return@flatMap emptyList()
            val minutes = java.time.Duration.between(r.startTime, r.endTime).toMinutes()
            OutsideWorkouts.load(kind, r.startTime.atZone(zone).toLocalDate(), minutes)
        }
        outsideCache = System.currentTimeMillis() to load
        return load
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

        /** Our exercises as Health Connect segment types; anything else is "other workout". */
        private val SEGMENT_TYPES = mapOf(
            "goblet_box_squat" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT,
            "wall_sit" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_SQUAT,
            "rdl" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_DEADLIFT,
            "db_row" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_ROW,
            "glute_bridge" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_HIP_THRUST,
            "split_squat" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_LUNGE,
            "ohp" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_SHOULDER_PRESS,
            "side_plank" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_PLANK,
            "db_curl" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_ARM_CURL,
            "hammer_curl" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_ARM_CURL,
            "overhead_tri_ext" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_TRICEPS_EXTENSION_TWO_ARM,
            "floor_tri_ext" to ExerciseSegment.EXERCISE_SEGMENT_TYPE_DUMBBELL_TRICEPS_EXTENSION_TWO_ARM,
        )

        private val OUTSIDE_KINDS = mapOf(
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING to OutsideWorkouts.Kind.RUN,
            ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL to OutsideWorkouts.Kind.RUN,
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING to OutsideWorkouts.Kind.CYCLE,
            ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY to OutsideWorkouts.Kind.CYCLE,
            ExerciseSessionRecord.EXERCISE_TYPE_HIKING to OutsideWorkouts.Kind.HIKE,
            ExerciseSessionRecord.EXERCISE_TYPE_SOCCER to OutsideWorkouts.Kind.SPORT,
            ExerciseSessionRecord.EXERCISE_TYPE_BASKETBALL to OutsideWorkouts.Kind.SPORT,
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL to OutsideWorkouts.Kind.SWIM,
            ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER to OutsideWorkouts.Kind.SWIM,
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING to OutsideWorkouts.Kind.ROW,
            ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE to OutsideWorkouts.Kind.ROW,
            ExerciseSessionRecord.EXERCISE_TYPE_ROCK_CLIMBING to OutsideWorkouts.Kind.CLIMB,
        )
    }
}
