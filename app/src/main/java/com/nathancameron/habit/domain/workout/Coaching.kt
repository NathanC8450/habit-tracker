package com.nathancameron.habit.domain.workout

/**
 * Exercise swaps (for missing kit, a busy space, or a joint that's grumbling) and warm-ups matched
 * to what a session trains.
 */
object Swaps {
    private val ALTERNATIVES: Map<String, List<String>> = mapOf(
        "goblet_box_squat" to listOf("split_squat", "wall_sit"),
        "split_squat" to listOf("goblet_box_squat", "wall_sit"),
        "wall_sit" to listOf("goblet_box_squat", "split_squat"),
        "rdl" to listOf("glute_bridge"),
        "glute_bridge" to listOf("rdl"),
        "calf_raise" to listOf("wall_sit"),
        "push_up" to listOf("close_grip_push_up", "ohp"),
        "close_grip_push_up" to listOf("push_up", "floor_tri_ext"),
        "ohp" to listOf("push_up"),
        "db_row" to listOf("band_row"),
        "band_row" to listOf("db_row"),
        "dead_bug" to listOf("bird_dog", "side_plank"),
        "bird_dog" to listOf("dead_bug", "side_plank"),
        "side_plank" to listOf("dead_bug", "bird_dog"),
        "db_curl" to listOf("hammer_curl"),
        "hammer_curl" to listOf("db_curl"),
        "overhead_tri_ext" to listOf("floor_tri_ext", "close_grip_push_up"),
        "floor_tri_ext" to listOf("overhead_tri_ext", "close_grip_push_up"),
    )

    /** Alternatives not already in the session (so a swap never doubles up an exercise). */
    fun forExercise(id: String, inSession: Collection<String> = emptyList()): List<Exercise> =
        ALTERNATIVES[id].orEmpty().filter { it !in inSession || it == id }.mapNotNull { Program.exercises[it] }
}

data class WarmUpMove(val name: String, val amount: String, val demoExerciseId: String? = null)

object WarmUps {
    private val GENERAL = listOf(WarmUpMove("March on the spot", "1 min"))
    private val BY_GROUP: Map<MuscleGroup, List<WarmUpMove>> = mapOf(
        MuscleGroup.LEGS to listOf(
            WarmUpMove("Bodyweight box squats, slow", "10", "goblet_box_squat"),
            WarmUpMove("Glute bridges with a 2 s squeeze", "8", "glute_bridge"),
            WarmUpMove("Leg swings, holding a wall", "10 each leg"),
        ),
        MuscleGroup.PUSH to listOf(
            WarmUpMove("Arm circles, small to big", "10 each way"),
            WarmUpMove("Counter push-ups, easy", "8", "push_up"),
        ),
        MuscleGroup.PULL to listOf(
            WarmUpMove("Band pull-aparts (or wall slides)", "12", "band_row"),
            WarmUpMove("Shoulder rolls", "10 back"),
        ),
        MuscleGroup.CORE to listOf(WarmUpMove("Bird dogs, slow", "5 each side", "bird_dog")),
        MuscleGroup.ARMS to listOf(
            WarmUpMove("Wrist circles", "10 each way"),
            WarmUpMove("Curls with no weight, full squeeze", "15", "db_curl"),
            WarmUpMove("Overhead reach and bend, no weight", "10", "overhead_tri_ext"),
        ),
    )

    /** General pulse-raiser, then moves for each muscle group the session uses, in the order they appear. */
    fun forTemplate(t: SessionTemplate): List<WarmUpMove> {
        val groups = t.exerciseIds.map(ExerciseCatalog::groupOf).distinct()
        return GENERAL + groups.flatMap { BY_GROUP[it].orEmpty() }.distinctBy { it.name }
    }
}
