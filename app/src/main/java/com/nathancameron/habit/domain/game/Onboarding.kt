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
    /** Stored in kg whatever unit you entered it in; tenths matter for lb/stone round-trips. */
    val weightKg: Double? = null,
    val heightUnit: HeightUnit = HeightUnit.FT_IN,
    val weightUnit: WeightUnit = WeightUnit.ST_LB,
    val gender: Gender = Gender.UNSAID,
    val goal: Goal = Goal.STRENGTH,
    val pushups: PushupBand = PushupBand.ZERO_TWO,
    val experience: Experience = Experience.NEW,
    val joints: Set<Joint> = emptySet(),
    /** The PAR-Q+ pre-exercise check. Only the outcome is kept, not the answers. */
    val readiness: Readiness = Readiness.UNANSWERED,
    /** Dumbbell weights you own, per dumbbell, in kg. Weights snap to these. */
    val dumbbellsKg: List<Double> = emptyList(),
)

enum class Readiness { UNANSWERED, CLEAR, CHECK_FIRST }

/**
 * The seven general-health questions of the PAR-Q+ (the standard pre-exercise screen), in plain
 * words. Any "yes" means: talk to a doctor or physio before starting, and show them the plan.
 */
object ReadinessCheck {
    val QUESTIONS = listOf(
        "Has a doctor ever said you have a heart condition or high blood pressure?",
        "Do you get chest pain at rest, in daily life, or when you're active?",
        "Have you lost your balance from dizziness, or passed out, in the last 12 months?",
        "Have you been diagnosed with any other long-term medical condition?",
        "Do you take prescribed medicine for a long-term condition?",
        "Do you have a bone, joint or muscle problem that more activity could make worse?",
        "Has a doctor said you should only exercise with medical supervision?",
    )

    fun outcome(answers: List<Boolean?>): Readiness = when {
        answers.any { it == true } -> Readiness.CHECK_FIRST
        answers.size == QUESTIONS.size && answers.all { it == false } -> Readiness.CLEAR
        else -> Readiness.UNANSWERED
    }

    const val NOT_MEDICAL_ADVICE =
        "This app gives general fitness guidance, not medical advice. Stop and get help if you feel chest pain, faintness, " +
            "unusual breathlessness or sharp joint pain."
}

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

    /** Exercises that load each joint most; flagged joints keep these on supported versions. */
    fun sensitiveTo(joint: Joint): Set<String> = when (joint) {
        Joint.KNEES -> KNEE_SENSITIVE
        Joint.BACK -> BACK_SENSITIVE
        Joint.SHOULDERS -> SHOULDER_SENSITIVE
        Joint.WRISTS -> WRIST_SENSITIVE
    }

    /** Which of [joints] an exercise loads. */
    fun jointsFor(exerciseId: String, joints: Set<Joint>): List<Joint> = joints.filter { exerciseId in sensitiveTo(it) }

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
        "heightUnit" to p.heightUnit.name,
        "weightUnit" to p.weightUnit.name,
        "gender" to p.gender.name,
        "goal" to p.goal.name,
        "pushups" to p.pushups.name,
        "experience" to p.experience.name,
        "joints" to p.joints.joinToString(",") { it.name },
        "readiness" to p.readiness.name,
        "dumbbells" to p.dumbbellsKg.joinToString(","),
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
            weightKg = m["weight"]?.toDoubleOrNull(),
            heightUnit = enumOr(HeightUnit.values(), "heightUnit", HeightUnit.FT_IN),
            weightUnit = enumOr(WeightUnit.values(), "weightUnit", WeightUnit.ST_LB),
            gender = enumOr(Gender.values(), "gender", Gender.UNSAID),
            goal = enumOr(Goal.values(), "goal", Goal.STRENGTH),
            pushups = enumOr(PushupBand.values(), "pushups", PushupBand.ZERO_TWO),
            experience = enumOr(Experience.values(), "experience", Experience.NEW),
            joints = m["joints"].orEmpty().split(",").mapNotNull { n -> Joint.values().firstOrNull { it.name == n } }.toSet(),
            readiness = enumOr(Readiness.values(), "readiness", Readiness.UNANSWERED),
            dumbbellsKg = m["dumbbells"].orEmpty().split(",").mapNotNull { it.toDoubleOrNull() }.distinct().sorted(),
        )
    }

    fun encodeLevels(levels: Map<String, Int>): String = levels.entries.joinToString(",") { "${it.key}:${it.value}" }

    fun decodeLevels(raw: String?): Map<String, Int> =
        raw.orEmpty().split(",").mapNotNull { part ->
            val i = part.indexOf(':')
            if (i < 0) null else part.substring(0, i) to (part.substring(i + 1).toIntOrNull() ?: return@mapNotNull null)
        }.toMap()
}

enum class HeightUnit(val label: String) { CM("cm"), FT_IN("ft & in") }

enum class WeightUnit(val label: String) { KG("kg"), ST_LB("st & lb"), LB("lb") }

/** Unit conversions. Height is stored in whole cm, weight in kg (one decimal). */
object Units {
    private const val CM_PER_INCH = 2.54
    private const val KG_PER_LB = 0.45359237

    fun cmFromFtIn(feet: Int, inches: Int): Int = Math.round((feet * 12 + inches) * CM_PER_INCH).toInt()

    /** Rounded to the nearest inch, carrying 12 in into a foot. */
    fun ftInFromCm(cm: Int): Pair<Int, Int> {
        val totalInches = Math.round(cm / CM_PER_INCH).toInt()
        return totalInches / 12 to totalInches % 12
    }

    fun kgFromLb(lb: Double): Double = round1(lb * KG_PER_LB)
    fun kgFromStLb(stone: Int, lb: Double): Double = kgFromLb(stone * 14 + lb)
    fun lbFromKg(kg: Double): Int = Math.round(kg / KG_PER_LB).toInt()
    fun stLbFromKg(kg: Double): Pair<Int, Int> {
        val lb = lbFromKg(kg)
        return lb / 14 to lb % 14
    }

    fun round1(x: Double): Double = Math.round(x * 10) / 10.0

    /** Sensible first guess from the phone's country: UK/Ireland know stone; the US uses lb. */
    fun defaultsFor(countryCode: String): Pair<HeightUnit, WeightUnit> = when (countryCode.uppercase()) {
        "GB", "IE" -> HeightUnit.FT_IN to WeightUnit.ST_LB
        "US", "LR", "MM" -> HeightUnit.FT_IN to WeightUnit.LB
        else -> HeightUnit.CM to WeightUnit.KG
    }

    fun formatHeight(cm: Int, unit: HeightUnit): String = when (unit) {
        HeightUnit.CM -> "$cm cm"
        HeightUnit.FT_IN -> ftInFromCm(cm).let { (f, i) -> "$f′ $i″" }
    }

    fun formatWeight(kg: Double, unit: WeightUnit): String = when (unit) {
        WeightUnit.KG -> "${round1(kg)} kg"
        WeightUnit.LB -> "${lbFromKg(kg)} lb"
        WeightUnit.ST_LB -> stLbFromKg(kg).let { (st, lb) -> "$st st $lb lb" }
    }
}
