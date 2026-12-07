package com.nathancameron.habit.domain.game

import com.nathancameron.habit.domain.workout.Program

enum class Goal(val label: String, val emoji: String, val blurb: String) {
    STRENGTH("Get stronger", "💪", "Progress your exercise levels week by week"),
    CONSISTENCY("Build consistency", "🔁", "Show up most days, even if it's small"),
    FAT_LOSS("Lose fat", "🔥", "Strength plus more daily movement"),
    ENERGY("More energy", "⚡", "Better sleep and daily habits"),
}

enum class Gender(val label: String) { MALE("Male"), FEMALE("Female"), OTHER("Other"), UNSAID("Prefer not to say") }

enum class PushupBand(val label: String) { ZERO_TWO("0–2"), THREE_TEN("3–10"), TEN_TWENTY("10–20"), TWENTY_PLUS("20+") }

enum class Experience(val label: String) {
    NEW("New, or years off"),
    SOME("On and off"),
    REGULAR("Train regularly"),
}

enum class Joint(val label: String) { KNEES("Knees"), BACK("Lower back"), SHOULDERS("Shoulders"), WRISTS("Wrists") }

/** Answers from the setup questionnaire. Body stats are optional and stay on the phone. */
data class Profile(
    val name: String = "",
    val heightCm: Int? = null,
    val weightKg: Int? = null,
    val gender: Gender = Gender.UNSAID,
    val goal: Goal = Goal.STRENGTH,
    val pushups: PushupBand = PushupBand.ZERO_TWO,
    val experience: Experience = Experience.NEW,
    val joints: Set<Joint> = emptySet(),
)

data class HabitSuggestion(val emoji: String, val name: String, val tier: Tier, val goals: Set<Goal>)

object Onboarding {

    val SUGGESTIONS: List<HabitSuggestion> = listOf(
        HabitSuggestion("🪥", "Brush teeth before bed", Tier.LIGHT, setOf(Goal.CONSISTENCY, Goal.ENERGY, Goal.STRENGTH)),
        HabitSuggestion("💧", "Drink 2 litres of water", Tier.LIGHT, Goal.values().toSet()),
        HabitSuggestion("🧴", "Skincare / moisturise", Tier.LIGHT, setOf(Goal.CONSISTENCY)),
        HabitSuggestion("🧹", "Tidy for 10 minutes", Tier.MEDIUM, setOf(Goal.CONSISTENCY)),
        HabitSuggestion("📵", "Phone down 30 min before bed", Tier.HEAVY, setOf(Goal.ENERGY, Goal.STRENGTH)),
        HabitSuggestion("🛏️", "In bed by 23:30", Tier.HEAVY, setOf(Goal.ENERGY, Goal.STRENGTH, Goal.FAT_LOSS)),
        HabitSuggestion("🍗", "Protein with every meal", Tier.MEDIUM, setOf(Goal.STRENGTH, Goal.FAT_LOSS)),
        HabitSuggestion("🥦", "Veg with dinner", Tier.LIGHT, setOf(Goal.FAT_LOSS, Goal.ENERGY)),
        HabitSuggestion("🚶", "Extra 10-minute walk", Tier.MEDIUM, setOf(Goal.FAT_LOSS, Goal.ENERGY)),
        HabitSuggestion("🧘", "5 minutes of stretching", Tier.LIGHT, setOf(Goal.STRENGTH, Goal.ENERGY)),
        HabitSuggestion("📖", "Read 10 pages", Tier.MEDIUM, setOf(Goal.CONSISTENCY)),
        HabitSuggestion("🍳", "Cook a meal at home", Tier.MEDIUM, setOf(Goal.FAT_LOSS)),
    )

    /** Pre-ticked suggestions for a goal: up to 5, so the first day isn't overwhelming. */
    fun suggestedFor(goal: Goal): List<HabitSuggestion> = SUGGESTIONS.filter { goal in it.goals }.take(5)

    private val KNEE_SENSITIVE = setOf("goblet_box_squat", "split_squat", "wall_sit")
    private val BACK_SENSITIVE = setOf("rdl")
    private val SHOULDER_SENSITIVE = setOf("ohp", "push_up")
    private val WRIST_SENSITIVE = setOf("push_up", "side_plank")

    /**
     * Starting level per exercise. Push-ups come straight from the push-up answer; everything
     * else from experience. Any joint you flagged keeps its exercises at level 1 (supported
     * versions) until your logs say otherwise.
     */
    fun startingLevels(p: Profile): Map<String, Int> {
        val base = when (p.experience) {
            Experience.NEW -> 1
            Experience.SOME -> 2
            Experience.REGULAR -> 2
        }
        val push = when (p.pushups) {
            PushupBand.ZERO_TWO -> 1
            PushupBand.THREE_TEN -> 2
            PushupBand.TEN_TWENTY -> 3
            PushupBand.TWENTY_PLUS -> 4
        }
        val capped = buildSet {
            if (Joint.KNEES in p.joints) addAll(KNEE_SENSITIVE)
            if (Joint.BACK in p.joints) addAll(BACK_SENSITIVE)
            if (Joint.SHOULDERS in p.joints) addAll(SHOULDER_SENSITIVE)
            if (Joint.WRISTS in p.joints) addAll(WRIST_SENSITIVE)
        }
        return Program.exercises.values.associate { e ->
            val wanted = if (e.id == "push_up") push else base
            e.id to (if (e.id in capped) 1 else wanted).coerceIn(1, e.maxLevel)
        }
    }

    // ---- storage as a simple key=value string (kept in the kv table; no JSON dependency)

    fun encode(p: Profile): String = listOf(
        "name" to p.name.replace(";", " ").replace("=", " "),
        "height" to (p.heightCm?.toString() ?: ""),
        "weight" to (p.weightKg?.toString() ?: ""),
        "gender" to p.gender.name,
        "goal" to p.goal.name,
        "pushups" to p.pushups.name,
        "experience" to p.experience.name,
        "joints" to p.joints.joinToString(",") { it.name },
    ).joinToString(";") { (k, v) -> "$k=$v" }

    fun decode(raw: String): Profile {
        val m = raw.split(";").mapNotNull { part ->
            val i = part.indexOf('=')
            if (i < 0) null else part.substring(0, i) to part.substring(i + 1)
        }.toMap()
        fun <T : Enum<T>> enumOr(values: Array<T>, key: String, default: T) =
            values.firstOrNull { it.name == m[key] } ?: default
        return Profile(
            name = m["name"] ?: "",
            heightCm = m["height"]?.toIntOrNull(),
            weightKg = m["weight"]?.toIntOrNull(),
            gender = enumOr(Gender.values(), "gender", Gender.UNSAID),
            goal = enumOr(Goal.values(), "goal", Goal.STRENGTH),
            pushups = enumOr(PushupBand.values(), "pushups", PushupBand.ZERO_TWO),
            experience = enumOr(Experience.values(), "experience", Experience.NEW),
            joints = m["joints"].orEmpty().split(",").mapNotNull { n -> Joint.values().firstOrNull { it.name == n } }.toSet(),
        )
    }

    fun encodeLevels(levels: Map<String, Int>): String = levels.entries.joinToString(",") { "${it.key}:${it.value}" }

    fun decodeLevels(raw: String?): Map<String, Int> =
        raw.orEmpty().split(",").mapNotNull { part ->
            val i = part.indexOf(':')
            if (i < 0) null else part.substring(0, i) to (part.substring(i + 1).toIntOrNull() ?: return@mapNotNull null)
        }.toMap()
}
