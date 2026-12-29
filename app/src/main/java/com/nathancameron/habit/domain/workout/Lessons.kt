package com.nathancameron.habit.domain.workout

/** A two-minute read on one training idea, tied to how the app works. */
data class Lesson(val id: String, val title: String, val summary: String, val paragraphs: List<String>, val source: String)

/**
 * Short lessons. Each says what the idea is, why it matters and how the app uses it. Numbers
 * come from the code constants where the app applies them, so the lesson and the app agree.
 */
object Lessons {
    val ALL: List<Lesson> = listOf(
        Lesson(
            "overload", "How you get stronger",
            "Do a little more over time, and your body adapts.",
            listOf(
                "Muscles and tendons adapt to what you ask of them. Ask for slightly more than last time, and they get stronger. Ask for the same forever, and progress stops.",
                "\"More\" can be one more rep, a harder version of the exercise, or a heavier weight. Small steps are the point: they add up and keep joints happy.",
                "The app does this for you. Each exercise is a ladder of levels with a rep range. Your targets go up a rep (or 5 seconds) from last time, and when you hit the top of the range on every set, you move up a level.",
            ),
            "ACSM position stand on progression models in resistance training",
        ),
        Lesson(
            "effort", "How hard a set should feel",
            "Stop with one or two good reps left.",
            listOf(
                "You don't need to go to failure to grow. Stopping when you could do one or two more clean reps gives nearly the same results, with less soreness and better form.",
                "That's what the effort buttons mean. Easy: three or more reps left. Good: about two left. Grind: none or one left.",
                "Good is the target. Easy for a whole level means you're ready to move on; Grind means stay at that level a little longer.",
            ),
            "Refalo et al., proximity-to-failure meta-analyses (2022–2023)",
        ),
        Lesson(
            "rest", "Rest between sets",
            "Long enough to do the next set well.",
            listOf(
                "Rest lets you repeat good-quality sets. Too short and the next set falls apart; too long just makes the session longer.",
                "For the main strength moves the app rests 75 to 90 seconds, and 45 seconds for core and easy keeper work. The timer keeps going with the screen off.",
                "Supersets save time by pairing two exercises for different muscles: one works while the other rests.",
            ),
            "Schoenfeld et al. 2016; ACSM guidelines",
        ),
        Lesson(
            "pain", "Effort, soreness and pain",
            "Muscle burn is fine. Sharp joint pain isn't.",
            listOf(
                "A burning feeling in the working muscle and soreness a day or two later are normal, especially when something is new. Soreness usually peaks 1 to 3 days after and fades on its own.",
                "Joint pain is different: in the joint itself, sharp, or getting worse as you go. Rate it from 0 to 10.",
                "0 to ${PainScale.AMBER_FROM - 1} is fine. ${PainScale.AMBER_FROM} to ${PainScale.RED_FROM - 1} means finish carefully, don't add load, and check it's settled by the next morning. ${PainScale.RED_FROM} or more means stop that exercise; the app drops it a level.",
                "Pain that lasts, or keeps coming back, is worth getting checked by a physio or doctor.",
            ),
            "Silbernagel et al. 2007, pain-monitoring model",
        ),
        Lesson(
            "warmup", "Warming up",
            "Five minutes, and a lighter first set.",
            listOf(
                "A short warm-up raises your temperature and rehearses the moves you're about to do. The warm-up card is matched to each session.",
                "For a heavier exercise, add a warm-up set: same reps at about half the weight. It's logged but doesn't count toward levelling up.",
            ),
            "Fradkin et al. 2010, warm-up and injury prevention",
        ),
        Lesson(
            "recovery", "Recovery and rest days",
            "Muscles grow between sessions, not during them.",
            listOf(
                "Give each muscle group about 48 hours between hard sessions. That's why the app warns you when a group worked hard yesterday.",
                "Very high volume in one day adds little: past about ${Recovery.ENOUGH_SETS.toInt()} sets for one muscle group, the app suggests saving it for next time.",
                "Sleep matters as much as training. Most adults need at least 7 hours.",
            ),
            "ACSM guidelines; Pelland et al. volume meta-regression; NHS sleep guidance",
        ),
        Lesson(
            "restart", "Missing a week",
            "Your strength waits for you. Ease back in.",
            listOf(
                "A week or two off costs very little strength. What fades first is the feel of the exercise, and tendons that aren't used to the load any more.",
                "So after ${Restart.AFTER_DAYS} or more days off, the app eases your first session back: bottom of each range and one set fewer. Your levels don't change.",
                "Consistency beats perfection. Two sessions a week, most weeks, is what builds results.",
            ),
            "Bosquet et al. 2013, detraining meta-analysis",
        ),
        Lesson(
            "settypes", "Warm-up sets, drop sets and supersets",
            "Three tools, and when to use them.",
            listOf(
                "Warm-up set: a lighter set before your working sets, to groove the move.",
                "Drop set: straight after your last set, take about 20% off the weight and do one more set close to failure. Good for arms near the end of a session; use it sparingly.",
                "Superset: alternate sets of two exercises for different muscles and rest after each pair. Same work, less time.",
                "Only working sets count toward levelling up, so extras never confuse your progress.",
            ),
            "Schoenfeld & Grgic 2018; Weakley et al. 2017",
        ),
    )

    fun byId(id: String): Lesson? = ALL.firstOrNull { it.id == id }
}
