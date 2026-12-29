package com.nathancameron.habit.domain.workout

import java.time.LocalDate

/** How a set is measured: counted reps, or a hold in seconds. */
enum class Measure { REPS, SECONDS }

/**
 * One rung on an exercise's ladder. With only 8 kg and 20 kg dumbbells (plus bands and
 * bodyweight), progress comes from variation, tempo and load together, so each exercise is
 * a ladder of levels rather than a weight number.
 */
data class Level(
    val number: Int,
    val name: String,
    val cue: String,
    val min: Int,
    val max: Int,
)

data class Exercise(
    val id: String,
    val name: String,
    val measure: Measure,
    val sets: Int,
    val perSide: Boolean,
    val jointNote: String?,
    val levels: List<Level>,
) {
    fun level(n: Int): Level = levels[n.coerceIn(1, levels.size) - 1]
    val maxLevel: Int get() = levels.size
}

/** MAIN and KEEPER run the weekly plan; BONUS is an optional extra (e.g. Arm day) that never replaces them. */
/** EXTRA holds exercises logged outside the plan (or added on a rest day). */
enum class SessionKind { MAIN, KEEPER, BONUS, EXTRA }

fun sessionEmoji(kind: SessionKind): String = when (kind) {
    SessionKind.MAIN -> "💪"
    SessionKind.KEEPER -> "✨"
    SessionKind.BONUS -> "💥"
    SessionKind.EXTRA -> "➕"
}

data class SessionTemplate(
    val id: String,
    val name: String,
    val kind: SessionKind,
    val minutes: Int,
    val exerciseIds: List<String>,
    /** Optional how-to-run-it note shown at the top of the session. */
    val description: String? = null,
)

/**
 * Nathan's beginner home strength plan.
 *
 * - Goal: get stronger. Two main sessions a week, at least one rest day between them.
 * - Every other evening: a 5–10 minute streak-keeper.
 * - Cardio: the daily 20-minute dog walk.
 * - Hypermobile knees: slow controlled reps, no locking out, no jumping, box/supported
 *   variations first, posterior-chain work to support the knee.
 * - Effort: stop about two reps short of failure. Failure is never the target.
 */
object Program {

    val warmUp: List<String> = listOf(
        "1 min marching on the spot",
        "10 slow box squats to a chair (bodyweight)",
        "10 arm circles each way",
        "10 band pull-aparts (or 10 wall slides)",
        "5 glute bridges with a 2 s squeeze",
    )

    private fun lv(n: Int, name: String, cue: String, min: Int, max: Int) = Level(n, name, cue, min, max)

    val exercises: Map<String, Exercise> = listOf(
        Exercise(
            id = "goblet_box_squat", name = "Box squat", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Knees track over toes. Sit back to the chair; don't snap the knees straight at the top.",
            levels = listOf(
                lv(1, "Bodyweight box squat", "3 s down to the chair, touch, stand", 8, 12),
                lv(2, "8 kg goblet box squat", "Hold one 8 kg at the chest", 8, 12),
                lv(3, "8 kg goblet, 2 s pause", "Pause just above the chair", 8, 12),
                lv(4, "20 kg goblet box squat", "Hold the 20 kg by the end, at the chest", 6, 10),
                lv(5, "20 kg goblet, 2 s pause", "Pause just above the chair", 8, 12),
            ),
        ),
        Exercise(
            id = "push_up", name = "Push-up", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Elbows about 45° from your sides. Stop just short of locking the elbows.",
            levels = listOf(
                lv(1, "Counter push-up", "Hands on the kitchen counter", 8, 12),
                lv(2, "Sofa/chair push-up", "Hands on a sturdy, lower surface", 8, 12),
                lv(3, "Floor push-up", "Full push-up, chest close to the floor", 5, 10),
                lv(4, "Tempo floor push-up", "3 s down, 1 s pause, push up", 6, 12),
                lv(5, "Feet-up push-up", "Feet on a low step", 6, 12),
            ),
        ),
        Exercise(
            id = "rdl", name = "Romanian deadlift", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Soft knees throughout. Push your hips back; stop when your hamstrings are stretched, not at the floor.",
            levels = listOf(
                lv(1, "2 × 8 kg RDL", "One dumbbell in each hand", 10, 15),
                lv(2, "2 × 8 kg RDL, 3 s down", "Slow lowering", 10, 15),
                lv(3, "20 kg RDL", "Both hands on the 20 kg", 8, 12),
                lv(4, "Supported single-leg RDL, 8 kg", "Fingertips on a wall for balance", 8, 12),
            ),
        ),
        Exercise(
            id = "db_row", name = "One-arm dumbbell row", measure = Measure.REPS, sets = 3, perSide = true,
            jointNote = "Brace on a chair or sofa arm. Pull the elbow to your hip and lower under control.",
            levels = listOf(
                lv(1, "8 kg row", "Log the weaker side", 8, 12),
                lv(2, "8 kg row, 3 s lower + pause", "Squeeze at the top", 8, 12),
                lv(3, "20 kg row", "Strict, no swinging", 6, 10),
                lv(4, "20 kg row", "Strict, no swinging", 10, 14),
            ),
        ),
        Exercise(
            id = "dead_bug", name = "Dead bug", measure = Measure.REPS, sets = 3, perSide = true,
            jointNote = "Lower back stays pressed into the floor. Slow is the point.",
            levels = listOf(
                lv(1, "Bent-knee dead bug", "Tap a heel down, alternate", 6, 10),
                lv(2, "Long-leg dead bug", "Reach the leg out long", 6, 10),
                lv(3, "Dead bug holding 8 kg", "Weight held over the chest", 6, 10),
            ),
        ),
        Exercise(
            id = "glute_bridge", name = "Glute bridge", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Squeeze your glutes at the top for 2 s; don't arch your lower back.",
            levels = listOf(
                lv(1, "Glute bridge", "Both feet down", 10, 15),
                lv(2, "8 kg glute bridge", "Dumbbell on your hips", 10, 15),
                lv(3, "20 kg glute bridge", "Dumbbell on your hips, on a towel", 10, 15),
                lv(4, "Single-leg glute bridge", "Log the weaker side", 8, 12),
            ),
        ),
        Exercise(
            id = "split_squat", name = "Split squat", measure = Measure.REPS, sets = 3, perSide = true,
            jointNote = "Hold a wall. Front knee tracks over your toes. Start with a short range and only go deeper while it's comfortable.",
            levels = listOf(
                lv(1, "Supported split squat, short range", "Hand on a wall, go halfway down", 6, 10),
                lv(2, "Supported split squat, full range", "Back knee towards the floor", 6, 10),
                lv(3, "Free split squat", "No support", 8, 12),
                lv(4, "8 kg split squat", "One 8 kg in each hand", 8, 12),
            ),
        ),
        Exercise(
            id = "ohp", name = "Dumbbell overhead press", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Ribs down. Stop just short of locking the elbows overhead.",
            levels = listOf(
                lv(1, "Seated 2 × 8 kg press", "Back against the sofa", 6, 10),
                lv(2, "Seated 2 × 8 kg press", "Back against the sofa", 10, 14),
                lv(3, "Standing 2 × 8 kg press", "Glutes tight", 8, 12),
                lv(4, "Standing press, 3 s lower", "Slow lowering", 8, 12),
            ),
        ),
        Exercise(
            id = "band_row", name = "Band row / pull-apart", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Shoulders down and back. Until the bands arrive, do 8 kg reverse flys instead.",
            levels = listOf(
                lv(1, "Light band pull-apart", "Arms straight, squeeze your shoulder blades", 12, 20),
                lv(2, "Medium band row", "Anchor the band in a door at chest height", 10, 15),
                lv(3, "Heavy band row", "Pause for 1 s at your chest", 10, 15),
            ),
        ),
        Exercise(
            id = "side_plank", name = "Side plank", measure = Measure.SECONDS, sets = 2, perSide = true,
            jointNote = "Hips in line with your body; stack your shoulder over your elbow.",
            levels = listOf(
                lv(1, "Side plank from knees", "Log the weaker side", 20, 40),
                lv(2, "Full side plank", "Feet stacked or staggered", 15, 30),
                lv(3, "Full side plank", "Feet stacked", 30, 45),
            ),
        ),
        Exercise(
            id = "wall_sit", name = "Wall sit", measure = Measure.SECONDS, sets = 2, perSide = false,
            jointNote = "Slide down only as far as is comfortable, no lower than thighs parallel. Keep your knees over your ankles.",
            levels = listOf(
                lv(1, "High wall sit", "Thighs above parallel", 20, 40),
                lv(2, "Parallel wall sit", "Thighs parallel to the floor", 20, 45),
            ),
        ),
        Exercise(
            id = "bird_dog", name = "Bird dog", measure = Measure.REPS, sets = 2, perSide = true,
            jointNote = "Reach long; don't hyperextend your back or elbow.",
            levels = listOf(
                lv(1, "Bird dog, 2 s hold", "Opposite arm and leg", 6, 10),
            ),
        ),
        Exercise(
            id = "calf_raise", name = "Calf raise", measure = Measure.REPS, sets = 2, perSide = false,
            jointNote = "Full range and slow; hold a wall.",
            levels = listOf(
                lv(1, "Two-leg calf raise", "2 s up, 2 s down", 12, 20),
                lv(2, "Single-leg calf raise", "Log the weaker side", 8, 15),
            ),
        ),
        // ---- Arm day (bonus): biceps & triceps for muscle growth ----
        Exercise(
            id = "db_curl", name = "Dumbbell curl", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Stop just short of locking your elbows at the bottom; hypermobile elbows snap straight.",
            levels = listOf(
                lv(1, "8 kg curl", "One 8 kg in each hand, palms up", 8, 12),
                lv(2, "8 kg curl", "One 8 kg in each hand, palms up", 12, 15),
                lv(3, "8 kg curl, 3 s lower", "Slow the lowering right down", 10, 15),
                lv(4, "8 kg curl, pause + 3 s lower", "1 s squeeze at the top, then 3 s down", 10, 15),
            ),
        ),
        Exercise(
            id = "hammer_curl", name = "Hammer curl", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Wrists neutral (thumbs up), elbows soft at the bottom.",
            levels = listOf(
                lv(1, "8 kg hammer curl", "Thumbs up, both arms together", 10, 15),
                lv(2, "8 kg hammer curl, 3 s lower", "Slow lowering", 10, 15),
                lv(3, "8 kg cross-body hammer curl, 3 s lower", "Curl towards the opposite shoulder", 12, 15),
            ),
        ),
        Exercise(
            id = "overhead_tri_ext", name = "Overhead triceps extension", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Seated with your back supported; stop just short of locking out overhead.",
            levels = listOf(
                lv(1, "8 kg overhead extension", "Both hands on one 8 kg", 12, 20),
                lv(2, "20 kg overhead extension", "Both hands cupping one end of the 20 kg", 6, 10),
                lv(3, "20 kg overhead extension", "Both hands cupping one end of the 20 kg", 10, 12),
                lv(4, "20 kg overhead extension, 3 s lower", "Slow lowering behind your head", 8, 12),
            ),
        ),
        Exercise(
            id = "close_grip_push_up", name = "Close-grip push-up", measure = Measure.REPS, sets = 3, perSide = false,
            jointNote = "Hands shoulder-width, elbows brushing your sides; stop short of locking out.",
            levels = listOf(
                lv(1, "Counter close-grip push-up", "Hands on the kitchen counter", 8, 15),
                lv(2, "Sofa close-grip push-up", "Hands on a sturdy, lower surface", 8, 15),
                lv(3, "Floor close-grip push-up", "Full push-up, narrow hands", 5, 12),
                lv(4, "Tempo floor close-grip push-up", "3 s down, push up", 6, 12),
            ),
        ),
        Exercise(
            id = "floor_tri_ext", name = "Lying triceps extension", measure = Measure.REPS, sets = 2, perSide = false,
            jointNote = "Upper arms stay still; lower the weights beside your head under control.",
            levels = listOf(
                lv(1, "2 × 8 kg lying extension", "Lying on the floor, palms facing each other", 12, 20),
                lv(2, "2 × 8 kg lying extension, 3 s lower", "Slow lowering", 12, 20),
            ),
        ),
    ).associateBy { it.id }

    val sessionA = SessionTemplate(
        id = "main_a", name = "Main A: squat, push, hinge, pull", kind = SessionKind.MAIN, minutes = 30,
        exerciseIds = listOf("goblet_box_squat", "push_up", "rdl", "db_row", "dead_bug"),
    )

    val sessionB = SessionTemplate(
        id = "main_b", name = "Main B: bridge, lunge, press, pull", kind = SessionKind.MAIN, minutes = 30,
        exerciseIds = listOf("glute_bridge", "split_squat", "ohp", "band_row", "side_plank"),
    )

    val keepers: List<SessionTemplate> = listOf(
        SessionTemplate("keeper_1", "Keeper: legs & back", SessionKind.KEEPER, 8, listOf("wall_sit", "band_row", "dead_bug")),
        SessionTemplate("keeper_2", "Keeper: push & hips", SessionKind.KEEPER, 8, listOf("glute_bridge", "push_up", "bird_dog")),
        SessionTemplate("keeper_3", "Keeper: control", SessionKind.KEEPER, 8, listOf("calf_raise", "side_plank", "goblet_box_squat")),
    )

    /** Optional extras. They earn XP and progress their own exercises but never replace a main session or keeper. */
    val bonuses: List<SessionTemplate> = listOf(
        SessionTemplate(
            id = "bonus_arms", name = "Arm day: biceps & triceps", kind = SessionKind.BONUS, minutes = 25,
            exerciseIds = listOf("db_curl", "overhead_tri_ext", "hammer_curl", "close_grip_push_up", "floor_tri_ext"),
            description = "For muscle growth: finish each set with 1–2 reps left. Short on time? Pair them up: " +
                "curl + overhead extension, then hammer curl + close-grip push-up, resting after each pair. " +
                "Skip it the evening before a main session, because rows and push-ups need fresh arms.",
        ),
    )

    /** Starts empty: you add whatever you did. */
    val extra = SessionTemplate(
        id = "extra", name = "Extra exercises", kind = SessionKind.EXTRA, minutes = 0, exerciseIds = emptyList(),
        description = "Log anything you did outside tonight's plan, or instead of it.",
    )

    val allTemplates: Map<String, SessionTemplate> =
        (listOf(sessionA, sessionB) + keepers + bonuses + extra).associateBy { it.id }

    /**
     * The dumbbell weight a level is written for, per hand, from its name ("2 × 8 kg RDL" → 8,
     * "20 kg row" → 20). Null for bodyweight and band levels. Used as the default weight to log.
     */
    fun levelWeightKg(level: Level): Double? =
        Regex("(\\d+(?:\\.\\d+)?) kg").find(level.name)?.groupValues?.get(1)?.toDoubleOrNull()

    /** Alternate A and B; start with A. */
    fun nextMain(lastMainTemplateId: String?): SessionTemplate =
        if (lastMainTemplateId == sessionA.id) sessionB else sessionA

    /** Rotate keepers by calendar day so consecutive evenings differ. */
    fun keeperFor(date: LocalDate): SessionTemplate =
        keepers[Math.floorMod(date.toEpochDay(), keepers.size.toLong()).toInt()]

    /**
     * Keepers use the exercise's working level but fewer sets, and are meant to feel easy.
     * The bar is "show up", not "train hard".
     */
    fun setsFor(template: SessionTemplate, exercise: Exercise): Int =
        if (template.kind == SessionKind.KEEPER) minOf(2, exercise.sets) else exercise.sets

    /**
     * Default rest between sets when an exercise has no guide. Strength and muscle-building moves rest
     * 75 to 90 s: a 2024 meta-analysis (Singer et al.) found a small benefit to resting more than 60 s
     * and none past 90 s. Core, calf and keeper work stays at 45 s on purpose.
     */
    fun restSecondsFor(kind: SessionKind): Int = if (kind == SessionKind.KEEPER) 45 else 90

    /** Rest for one exercise: from its guide, but keepers stay brisk (45 s at most). */
    fun restSecondsFor(kind: SessionKind, exerciseId: String): Int {
        val guided = ExerciseGuides.forExercise(exerciseId)?.restSeconds ?: restSecondsFor(kind)
        return if (kind == SessionKind.KEEPER) minOf(guided, 45) else guided
    }

    /** How far back a session or walk can be backfilled from paper notes. */
    const val BACKFILL_DAYS = 14L
}
