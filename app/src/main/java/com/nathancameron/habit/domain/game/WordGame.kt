package com.nathancameron.habit.domain.game

import java.time.LocalDate

enum class LetterState { HIT, PRESENT, MISS }

data class WordDay(
    val date: LocalDate,
    val guesses: List<String>,
) {
    val answer: String get() = WordGame.answerFor(date)
    val solved: Boolean get() = guesses.lastOrNull() == answer
    val finished: Boolean get() = solved || guesses.size >= WordGame.MAX_GUESSES
}

sealed interface GuessResult {
    data class Accepted(val day: WordDay) : GuessResult
    data class Rejected(val reason: String) : GuessResult
}

/**
 * Daily five-letter word, six guesses (proof of concept for the mini-games). Everyone playing on the
 * same date gets the same word. Guesses must be 5 letters; there's no full dictionary check yet,
 * so guesses aren't limited to real words.
 */
object WordGame {
    const val LENGTH = 5
    const val MAX_GUESSES = 6

    fun answerFor(date: LocalDate): String =
        ANSWERS[Math.floorMod(date.toEpochDay() * 7919 + 13, ANSWERS.size.toLong()).toInt()]

    fun normalise(raw: String): String = raw.trim().uppercase()

    fun guess(day: WordDay, raw: String): GuessResult {
        if (day.finished) return GuessResult.Rejected("Today's word is done. Come back tomorrow!")
        val g = normalise(raw)
        if (g.length != LENGTH) return GuessResult.Rejected("Guesses are $LENGTH letters")
        if (!g.all { it in 'A'..'Z' }) return GuessResult.Rejected("Letters only")
        if (g in day.guesses) return GuessResult.Rejected("Already tried that one")
        return GuessResult.Accepted(day.copy(guesses = day.guesses + g))
    }

    /** Standard scoring, including repeated letters: hits are claimed first, then presents left to right. */
    fun evaluate(guess: String, answer: String): List<LetterState> {
        val result = MutableList(LENGTH) { LetterState.MISS }
        val remaining = mutableMapOf<Char, Int>()
        for (i in 0 until LENGTH) {
            if (guess[i] == answer[i]) result[i] = LetterState.HIT
            else remaining[answer[i]] = (remaining[answer[i]] ?: 0) + 1
        }
        for (i in 0 until LENGTH) {
            if (result[i] == LetterState.HIT) continue
            val left = remaining[guess[i]] ?: 0
            if (left > 0) {
                result[i] = LetterState.PRESENT
                remaining[guess[i]] = left - 1
            }
        }
        return result
    }

    /** Best state per letter across all guesses, for colouring the keyboard. */
    fun keyboard(day: WordDay): Map<Char, LetterState> {
        val best = mutableMapOf<Char, LetterState>()
        day.guesses.forEach { g ->
            evaluate(g, day.answer).forEachIndexed { i, s ->
                val c = g[i]
                val prev = best[c]
                if (prev == null || s.ordinal < prev.ordinal) best[c] = s
            }
        }
        return best
    }

    /** XP and coins when a day finishes: fewer guesses pay more; losing still pays a little for playing. */
    fun reward(day: WordDay): Pair<Int, Int> =
        if (day.solved) (70 - 10 * day.guesses.size) to SOLVE_COINS else PLAY_XP to PLAY_COINS

    /** XP for solving on the first guess; each extra guess costs 10. */
    const val BEST_XP = 60
    const val SOLVE_COINS = 10
    const val PLAY_XP = 10
    const val PLAY_COINS = 2

    val ANSWERS: List<String> = """
        ABOUT ABOVE ACTOR ADAPT ADMIT ADOPT ADULT AFTER AGAIN AGENT AGREE AHEAD ALARM ALBUM ALERT
        ALIKE ALIVE ALLOW ALONE ALONG ALTER AMONG ANGER ANGLE ANGRY APART APPLE APPLY ARENA ARGUE
        ARISE ARMOR ARROW ASIDE ASSET AVOID AWAKE AWARD AWARE BACON BADGE BAKER BASIC BEACH BEARD
        BEAST BEGIN BEING BELOW BENCH BERRY BIRTH BLACK BLADE BLAME BLANK BLAST BLEND BLIND BLOCK
        BLOOM BOARD BOOST BOOTH BOUND BRAIN BRAND BRAVE BREAD BREAK BRICK BRIDE BRIEF BRING BROAD
        BROOK BROWN BRUSH BUILD BUNCH BURST CABIN CABLE CAMEL CANDY CARGO CARRY CATCH CAUSE CHAIN
        CHAIR CHALK CHARM CHART CHASE CHEAP CHECK CHEEK CHEER CHESS CHEST CHIEF CHILD CHILL CHOIR
        CLAIM CLASS CLEAN CLEAR CLERK CLICK CLIFF CLIMB CLOCK CLOSE CLOUD COACH COAST COUNT COURT
        COVER CRAFT CRANE CRASH CRAZY CREAM CRISP CROSS CROWD CROWN CRUST CURVE CYCLE DAILY DAIRY
        DANCE DEALT DECAY DELAY DEPTH DIARY DIRTY DOUBT DOUGH DRAFT DRAIN DRAMA DREAM DRESS DRIFT
        DRINK DRIVE EAGER EAGLE EARLY EARTH EIGHT ELBOW ELDER EMPTY ENJOY ENTER ENTRY EQUAL ERROR
        EVENT EVERY EXACT EXIST EXTRA FAITH FALSE FANCY FAULT FEAST FENCE FERRY FIELD FIFTY FIGHT
        FINAL FLAME FLASH FLEET FLOAT FLOOR FLOUR FLUID FOCUS FORCE FORGE FORTH FOUND FRAME FRESH
        FRONT FROST FRUIT FUNNY GHOST GIANT GLASS GLOBE GLORY GLOVE GRACE GRADE GRAIN GRAND GRANT
        GRAPE GRASS GREAT GREEN GREET GRIND GROUP GROWN GUARD GUESS GUEST GUIDE HABIT HAPPY HARSH
        HEART HEAVY HEDGE HONEY HORSE HOTEL HOUSE HUMAN HUMOR IDEAL IMAGE INDEX INNER INPUT ISSUE
        JELLY JEWEL JOINT JUDGE JUICE KNIFE KNOCK KNOWN LABEL LARGE LASER LATER LAUGH LAYER LEARN
        LEMON LEVEL LIGHT LIMIT LINEN LOCAL LOGIC LOOSE LUCKY LUNCH MAGIC MAJOR MAKER MANGO MARCH
        MATCH MAYBE MEDAL MERCY MERRY METAL MIGHT MINOR MIXED MODEL MONEY MONTH MORAL MOTOR MOUNT
        MOUSE MOUTH MOVIE MUSIC NERVE NEVER NIGHT NOBLE NOISE NORTH NOVEL NURSE OCEAN OFFER OFTEN
        OLIVE ONION ORBIT ORDER OTHER OUTER OWNER PAINT PANEL PAPER PARTY PASTA PATCH PEACE PEACH
        PEARL PHASE PHONE PHOTO PIANO PIECE PILOT PITCH PIZZA PLACE PLAIN PLANE PLANT PLATE POINT
        POLAR POUND POWER PRESS PRICE PRIDE PRIME PRINT PRIZE PROOF PROUD PUPIL QUEEN QUEST QUICK
        QUIET QUOTE RADIO RAISE RANGE RAPID RATIO REACH READY RELAX REPLY RIDER RIDGE RIGHT RIVER
        ROAST ROBIN ROBOT ROCKY ROUND ROUTE ROYAL RURAL SALAD SAUCE SCALE SCENE SCOPE SCORE SENSE
        SERVE SEVEN SHADE SHAKE SHAPE SHARE SHARP SHEEP SHELF SHELL SHIFT SHINE SHIRT SHOCK SHORE
        SHORT SIGHT SKILL SLEEP SLICE SLIDE SMALL SMART SMILE SMOKE SNACK SOLID SOLVE SOUND SOUTH
        SPACE SPARE SPARK SPEAK SPEED SPEND SPICE SPOON SPORT STAGE STAIR STAMP STAND START STEAM
        STEEL STICK STILL STONE STORM STORY STOVE STRAW STUDY STYLE SUGAR SUNNY SUPER SWEET SWIFT
        TABLE TASTE TEACH THEME THICK THING THINK THREE THROW THUMB TIGER TIRED TOAST TODAY TOKEN
        TOOTH TOPIC TORCH TOTAL TOUCH TOWER TRACK TRADE TRAIL TRAIN TREAT TREND TRIAL TRUCK TRUST
        TRUTH TWIST UNCLE UNDER UNION UNITY UPPER UPSET URBAN USUAL VALID VALUE VIDEO VISIT VITAL
        VOICE WASTE WATCH WATER WHEAT WHEEL WHITE WHOLE WOMAN WORLD WORRY WORTH WOUND WRIST WRITE
        YIELD YOUNG YOUTH ZEBRA
    """.trimIndent().split(Regex("\\s+")).filter { it.isNotBlank() }
}
