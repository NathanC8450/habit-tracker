package com.nathancameron.habit.domain.workout

import java.net.URLEncoder

/**
 * How to do an exercise well: what it trains, the steps, rest between sets, and form dos and don'ts.
 * Links are searches rather than specific pages/videos, so they never go stale or break.
 */
data class ExerciseGuide(
    val type: String,
    val restSeconds: Int,
    val steps: List<String>,
    val dos: List<String>,
    val donts: List<String>,
    /** What to search for, e.g. "dumbbell hammer curl". */
    val searchTerm: String,
) {
    val youtubeUrl: String get() = "https://www.youtube.com/results?search_query=" + enc("$searchTerm proper form")
    val wikiHowUrl: String get() = "https://www.google.com/search?q=" + enc("site:wikihow.com how to do $searchTerm")

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}

object ExerciseGuides {

    val all: Map<String, ExerciseGuide> = mapOf(
        "goblet_box_squat" to ExerciseGuide(
            type = "Legs: squat (quads and glutes)", restSeconds = 90,
            steps = listOf(
                "Stand in front of a chair, feet shoulder-width, toes slightly out.",
                "Hold the dumbbell vertically at your chest (if the level uses one).",
                "Sit back and down over 3 seconds until you lightly touch the chair.",
                "Drive through your whole foot to stand, keeping your chest up.",
            ),
            dos = listOf("Push your knees out in line with your toes", "Keep your weight in your mid-foot and heels", "Touch the chair, don't flop onto it"),
            donts = listOf("Don't let your knees cave inwards", "Don't snap your knees straight at the top", "Don't round your lower back at the bottom"),
            searchTerm = "goblet box squat",
        ),
        "push_up" to ExerciseGuide(
            type = "Chest, shoulders and triceps: push", restSeconds = 90,
            steps = listOf(
                "Hands slightly wider than your shoulders on the counter, sofa or floor.",
                "Make a straight line from your head to your heels and brace your stomach.",
                "Lower your chest towards your hands with elbows about 45° from your body.",
                "Push the surface away until your arms are almost straight.",
            ),
            dos = listOf("Squeeze your glutes to keep your hips level", "Lower under control", "Use a higher incline if form breaks"),
            donts = listOf("Don't let your hips sag or pike up", "Don't flare your elbows out to 90°", "Don't lock your elbows hard at the top"),
            searchTerm = "push up",
        ),
        "rdl" to ExerciseGuide(
            type = "Hamstrings and glutes: hinge", restSeconds = 90,
            steps = listOf(
                "Stand tall holding the dumbbells in front of your thighs, knees softly bent.",
                "Push your hips back as if closing a door with your bum, sliding the weights down your legs.",
                "Stop when you feel a strong hamstring stretch (usually around mid-shin).",
                "Drive your hips forward to stand up, squeezing your glutes.",
            ),
            dos = listOf("Keep the weights close to your legs", "Keep a flat back and long neck", "Keep the same soft knee bend throughout"),
            donts = listOf("Don't round your back to reach lower", "Don't turn it into a squat", "Don't lean back at the top"),
            searchTerm = "dumbbell romanian deadlift",
        ),
        "db_row" to ExerciseGuide(
            type = "Upper back and biceps: pull", restSeconds = 75,
            steps = listOf(
                "Put one hand and knee on a chair or sofa arm, with your back flat.",
                "Let the dumbbell hang straight down from your shoulder.",
                "Pull your elbow back towards your hip until the weight reaches your ribs.",
                "Lower it slowly to a full stretch, then switch sides after the set.",
            ),
            dos = listOf("Lead with your elbow, not your hand", "Squeeze your shoulder blade back at the top", "Keep your hips square"),
            donts = listOf("Don't twist or jerk your body to lift", "Don't shrug the weight up towards your ear", "Don't rush the lowering"),
            searchTerm = "one arm dumbbell row",
        ),
        "dead_bug" to ExerciseGuide(
            type = "Core: anti-extension", restSeconds = 45,
            steps = listOf(
                "Lie on your back, arms up to the ceiling, knees bent at 90° over your hips.",
                "Press your lower back into the floor and breathe out.",
                "Slowly lower the opposite arm and leg towards the floor.",
                "Return and switch sides. Each side counts as one rep.",
            ),
            dos = listOf("Move slowly, about 3 seconds out", "Keep your lower back glued to the floor", "Breathe out as you reach"),
            donts = listOf("Don't let your back arch off the floor", "Don't hold your breath", "Don't rush the reps"),
            searchTerm = "dead bug exercise",
        ),
        "glute_bridge" to ExerciseGuide(
            type = "Glutes and hamstrings: bridge", restSeconds = 75,
            steps = listOf(
                "Lie on your back, knees bent, feet flat and hip-width apart.",
                "Tuck your ribs down and push through your heels.",
                "Lift your hips until your body is straight from knees to shoulders.",
                "Squeeze your glutes for 2 seconds, then lower slowly.",
            ),
            dos = listOf("Drive through your heels", "Squeeze your glutes hard at the top", "Rest the weight on a towel over your hips"),
            donts = listOf("Don't arch your lower back to get higher", "Don't let your knees fall in or out", "Don't bounce off the floor"),
            searchTerm = "glute bridge",
        ),
        "split_squat" to ExerciseGuide(
            type = "Legs: single-leg (quads and glutes)", restSeconds = 75,
            steps = listOf(
                "Stand in a long split stance with a hand on the wall for balance.",
                "Keep your torso upright and weight mostly on your front foot.",
                "Lower your back knee towards the floor in a straight line down.",
                "Push through your front heel to rise. Do all reps, then switch legs.",
            ),
            dos = listOf("Keep your front knee over your toes", "Only go as deep as is comfortable", "Use the wall: balance isn't the goal"),
            donts = listOf("Don't let your front knee cave inwards", "Don't push off your back foot", "Don't snap your knees straight at the top"),
            searchTerm = "split squat",
        ),
        "ohp" to ExerciseGuide(
            type = "Shoulders and triceps: press", restSeconds = 90,
            steps = listOf(
                "Sit tall (or stand) with the dumbbells at shoulder height, palms forward or facing in.",
                "Brace your stomach and keep your ribs down.",
                "Press up until your arms are nearly straight overhead.",
                "Lower slowly back to your shoulders.",
            ),
            dos = listOf("Keep your wrists stacked over your elbows", "Press slightly back so the weights end over your ears", "Squeeze your glutes if standing"),
            donts = listOf("Don't arch your lower back to push", "Don't lock your elbows hard overhead", "Don't let the weights drift forward"),
            searchTerm = "dumbbell shoulder press",
        ),
        "band_row" to ExerciseGuide(
            type = "Upper back: pull", restSeconds = 75,
            steps = listOf(
                "Anchor the band at chest height in a closed door (or hold it for pull-aparts).",
                "Stand tall with your arms straight in front and the band slightly tight.",
                "Pull your elbows back past your body (or pull the band apart to your chest).",
                "Pause for 1 second, then return slowly.",
            ),
            dos = listOf("Squeeze your shoulder blades together", "Keep your shoulders down away from your ears", "Control the band on the way back"),
            donts = listOf("Don't lean back to cheat", "Don't shrug", "Don't let the band snap your arms forward"),
            searchTerm = "resistance band row",
        ),
        "side_plank" to ExerciseGuide(
            type = "Core: obliques (side)", restSeconds = 45,
            steps = listOf(
                "Lie on your side with your elbow directly under your shoulder.",
                "Stack your knees (easier) or feet (harder).",
                "Lift your hips so your body forms a straight line.",
                "Hold, breathing steadily, then switch sides.",
            ),
            dos = listOf("Push the floor away with your forearm", "Keep your hips high and forward", "Breathe normally"),
            donts = listOf("Don't let your hips sag", "Don't roll forward or back", "Don't sink into your shoulder"),
            searchTerm = "side plank",
        ),
        "wall_sit" to ExerciseGuide(
            type = "Legs: isometric (quads)", restSeconds = 60,
            steps = listOf(
                "Stand with your back against a wall, feet about 50 cm out.",
                "Slide down until your knees are bent (higher is easier).",
                "Keep your knees over your ankles and your back flat on the wall.",
                "Hold, then stand up by walking your hands up your thighs.",
            ),
            dos = listOf("Stay high if your knees complain", "Spread your weight through your whole foot", "Breathe through it"),
            donts = listOf("Don't let your knees drift forward off your ankles", "Don't let your knees cave in", "Don't go below parallel"),
            searchTerm = "wall sit",
        ),
        "bird_dog" to ExerciseGuide(
            type = "Core: stability (back-friendly)", restSeconds = 45,
            steps = listOf(
                "Start on hands and knees, with hands under shoulders and knees under hips.",
                "Brace your stomach as if you're about to be poked.",
                "Reach one arm forward and the opposite leg back until they're level with your body.",
                "Hold for 2 seconds, return, and switch sides.",
            ),
            dos = listOf("Reach long, not high", "Keep your hips level, like there's a glass of water on your back", "Move slowly"),
            donts = listOf("Don't arch your back as your leg rises", "Don't lock your supporting elbow", "Don't rotate your hips"),
            searchTerm = "bird dog exercise",
        ),
        "calf_raise" to ExerciseGuide(
            type = "Calves", restSeconds = 45,
            steps = listOf(
                "Stand with the balls of your feet on a step, holding a wall.",
                "Lower your heels slowly below the step for a stretch.",
                "Rise up as high as you can onto your toes.",
                "Pause at the top, then lower over 2 seconds.",
            ),
            dos = listOf("Use the full range: deep stretch to high toes", "Go slowly", "Keep your knees softly straight"),
            donts = listOf("Don't bounce at the bottom", "Don't roll onto your outer toes", "Don't lock your knees back"),
            searchTerm = "calf raise",
        ),
        "db_curl" to ExerciseGuide(
            type = "Biceps: isolation", restSeconds = 75,
            steps = listOf(
                "Stand tall with a dumbbell in each hand, palms facing forward.",
                "Pin your elbows to your sides.",
                "Curl the weights up towards your shoulders, squeezing at the top.",
                "Lower over 3 seconds to almost straight arms.",
            ),
            dos = listOf("Keep your elbows still at your sides", "Squeeze your biceps hard at the top", "Make the lowering slow; that's where growth comes from with light weights"),
            donts = listOf("Don't swing your body to lift", "Don't let your elbows drift forward", "Don't snap your elbows straight at the bottom"),
            searchTerm = "dumbbell bicep curl",
        ),
        "hammer_curl" to ExerciseGuide(
            type = "Biceps and forearms: isolation", restSeconds = 75,
            steps = listOf(
                "Hold the dumbbells by your sides with thumbs pointing forward.",
                "Keep your elbows by your ribs.",
                "Curl up, keeping your thumbs up the whole way.",
                "Lower slowly to almost straight arms.",
            ),
            dos = listOf("Keep your wrists straight", "Keep the movement strict and slow", "Feel the outer arm and forearm working"),
            donts = listOf("Don't swing the weights", "Don't rotate your palms up", "Don't lock out at the bottom"),
            searchTerm = "dumbbell hammer curl",
        ),
        "overhead_tri_ext" to ExerciseGuide(
            type = "Triceps: isolation (long head)", restSeconds = 75,
            steps = listOf(
                "Sit with your back supported and hold one dumbbell overhead with both hands cupping one end.",
                "Point your elbows forward and keep them fairly close.",
                "Lower the weight behind your head until you feel a stretch in the backs of your arms.",
                "Extend back up to just short of locked out.",
            ),
            dos = listOf("Keep your elbows pointing forward, not flaring wide", "Keep your ribs down and your back on the chair", "Get a deep stretch at the bottom"),
            donts = listOf("Don't arch your lower back", "Don't let your elbows splay out", "Don't use a weight you can't control behind your head"),
            searchTerm = "seated overhead dumbbell tricep extension",
        ),
        "close_grip_push_up" to ExerciseGuide(
            type = "Triceps and chest: push", restSeconds = 75,
            steps = listOf(
                "Place your hands shoulder-width apart (narrower than a normal push-up).",
                "Make a straight line from your head to your heels.",
                "Lower with your elbows brushing your sides.",
                "Press back up, focusing on straightening your arms with your triceps.",
            ),
            dos = listOf("Tuck your elbows close to your body", "Keep your body rigid", "Use an incline so you get at least 6 good reps"),
            donts = listOf("Don't put your hands so close they touch (it's hard on your wrists)", "Don't let your hips sag", "Don't lock your elbows hard at the top"),
            searchTerm = "close grip push up",
        ),
        "floor_tri_ext" to ExerciseGuide(
            type = "Triceps: isolation", restSeconds = 75,
            steps = listOf(
                "Lie on your back holding the dumbbells above your chest, palms facing each other.",
                "Keep your upper arms still and pointing at the ceiling.",
                "Bend your elbows to lower the weights beside your head.",
                "Extend back up to just short of locked out.",
            ),
            dos = listOf("Move only at your elbows", "Lower slowly, beside your ears, not onto your face", "Squeeze your triceps at the top"),
            donts = listOf("Don't let your elbows drift back over your head", "Don't flare your elbows wide", "Don't bang your elbows straight"),
            searchTerm = "lying dumbbell tricep extension",
        ),
    )

    fun forExercise(id: String): ExerciseGuide? = all[id]
}
