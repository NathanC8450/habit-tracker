package com.nathancameron.habit.domain.workout

enum class MuscleGroup(val label: String, val emoji: String) {
    LEGS("Legs & glutes", "🦵"),
    PUSH("Push", "🫸"),
    PULL("Pull", "🫷"),
    CORE("Core", "🎯"),
    ARMS("Arms", "💪"),
}

data class CatalogEntry(
    val exercise: Exercise,
    val guide: ExerciseGuide?,
    val group: MuscleGroup,
    /** Your working level (1 if you've never progressed it). */
    val level: Int,
    /** Sessions that include it, e.g. "Main A", "Arm day". */
    val usedIn: List<SessionTemplate>,
)

/** The exercise library: every exercise with its guide, group, your level and where it's used. */
object ExerciseCatalog {

    private val GROUPS: Map<String, MuscleGroup> = mapOf(
        "goblet_box_squat" to MuscleGroup.LEGS, "rdl" to MuscleGroup.LEGS, "glute_bridge" to MuscleGroup.LEGS,
        "split_squat" to MuscleGroup.LEGS, "wall_sit" to MuscleGroup.LEGS, "calf_raise" to MuscleGroup.LEGS,
        "push_up" to MuscleGroup.PUSH, "ohp" to MuscleGroup.PUSH, "close_grip_push_up" to MuscleGroup.PUSH,
        "db_row" to MuscleGroup.PULL, "band_row" to MuscleGroup.PULL,
        "dead_bug" to MuscleGroup.CORE, "side_plank" to MuscleGroup.CORE, "bird_dog" to MuscleGroup.CORE,
        "db_curl" to MuscleGroup.ARMS, "hammer_curl" to MuscleGroup.ARMS,
        "overhead_tri_ext" to MuscleGroup.ARMS, "floor_tri_ext" to MuscleGroup.ARMS,
    )

    fun groupOf(exerciseId: String): MuscleGroup = GROUPS[exerciseId] ?: MuscleGroup.CORE

    /** Short, friendly session names for "Used in". */
    fun shortName(t: SessionTemplate): String = when (t.id) {
        "main_a" -> "Main A"
        "main_b" -> "Main B"
        "bonus_arms" -> "Arm day"
        else -> if (t.kind == SessionKind.KEEPER) "Keeper ${t.id.substringAfterLast('_')}" else t.name.substringBefore(':')
    }

    fun entries(levels: Map<String, Int>): List<CatalogEntry> {
        val templates = Program.allTemplates.values.toList()
        return Program.exercises.values.map { e ->
            CatalogEntry(
                exercise = e,
                guide = ExerciseGuides.forExercise(e.id),
                group = groupOf(e.id),
                level = (levels[e.id] ?: 1).coerceIn(1, e.maxLevel),
                usedIn = templates.filter { e.id in it.exerciseIds },
            )
        }.sortedWith(compareBy({ it.group.ordinal }, { it.exercise.name }))
    }

    /** Case-insensitive match on name, type (e.g. "triceps") or any level name (e.g. "20 kg"). */
    fun filter(entries: List<CatalogEntry>, query: String, group: MuscleGroup?): List<CatalogEntry> {
        val q = query.trim().lowercase()
        return entries.filter { c ->
            (group == null || c.group == group) && (q.isEmpty() ||
                c.exercise.name.lowercase().contains(q) ||
                c.guide?.type?.lowercase()?.contains(q) == true ||
                c.exercise.levels.any { it.name.lowercase().contains(q) })
        }
    }

    /** Tonight's exercises in session order (empty on a done day). */
    fun forTemplate(entries: List<CatalogEntry>, template: SessionTemplate?): List<CatalogEntry> {
        template ?: return emptyList()
        val byId = entries.associateBy { it.exercise.id }
        return template.exerciseIds.mapNotNull { byId[it] }
    }
}
