package com.nathancameron.habit.ui.onboarding

import com.nathancameron.habit.ui.theme.TimeField
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.nathancameron.habit.ui.theme.AppTextField
import com.nathancameron.habit.ui.theme.RulerPicker
import com.nathancameron.habit.domain.input.Rulers
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nathancameron.habit.data.SettingsRepository
import com.nathancameron.habit.domain.GameService
import com.nathancameron.habit.domain.WorkoutService
import com.nathancameron.habit.domain.game.Experience
import com.nathancameron.habit.domain.game.Gender
import com.nathancameron.habit.domain.game.Goal
import com.nathancameron.habit.domain.game.HabitSuggestion
import com.nathancameron.habit.domain.game.HeightUnit
import com.nathancameron.habit.domain.game.Units
import com.nathancameron.habit.domain.game.WeightUnit
import com.nathancameron.habit.domain.game.Joint
import com.nathancameron.habit.domain.game.Onboarding
import com.nathancameron.habit.domain.game.Profile
import com.nathancameron.habit.domain.game.PushupBand
import com.nathancameron.habit.domain.game.Readiness
import com.nathancameron.habit.domain.game.ReadinessCheck
import com.nathancameron.habit.reminders.ReminderScheduler
import com.nathancameron.habit.ui.game.TierLabel
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private const val STEPS = 7

/**
 * Seven short steps: name → readiness check → about you (optional) → goal → fitness → habits → reminder.
 * What each answer changes is said on screen, so nothing is asked "just because".
 */
@Composable
fun OnboardingScreen(
    initial: Profile?,
    game: GameService,
    workout: WorkoutService,
    settings: SettingsRepository,
    onDone: () -> Unit,
    /** Shows a "Fill from Health Connect" button when Health Connect is available. */
    healthImport: (@Composable (onValues: (heightCm: Int?, weightKg: Double?) -> Unit) -> Unit)? = null,
) {
    var step by remember { mutableIntStateOf(0) }
    var profile by remember { mutableStateOf(initial ?: Profile()) }
    val (defaultH, defaultW) = remember { Units.defaultsFor(java.util.Locale.getDefault().country) }
    var heightUnit by remember { mutableStateOf(initial?.heightUnit ?: defaultH) }
    var weightUnit by remember { mutableStateOf(initial?.weightUnit ?: defaultW) }
    // Stored canonically (cm, kg); the rulers show whichever unit is picked. Null = skipped.
    var heightCm by remember { mutableStateOf(initial?.heightCm) }
    var weightKg by remember { mutableStateOf(initial?.weightKg) }
    var picks by remember { mutableStateOf(Onboarding.suggestedFor(profile.goal).toSet()) }
    var reminder by remember { mutableStateOf(SettingsRepository.DEFAULT_REMINDER) }
    var saving by remember { mutableStateOf(false) }
    val readiness = remember { androidx.compose.runtime.mutableStateListOf<Boolean?>().apply { addAll(List(ReadinessCheck.QUESTIONS.size) { null }) } }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun finish() {
        if (saving) return
        saving = true
        val answered = ReadinessCheck.outcome(readiness)
        val final = profile.copy(
            heightCm = heightCm, weightKg = weightKg, heightUnit = heightUnit, weightUnit = weightUnit,
            readiness = if (answered == Readiness.UNANSWERED) profile.readiness else answered,
        )
        scope.launch {
            game.completeOnboarding(final, Onboarding.SUGGESTIONS.filter { it in picks })
            workout.recomputeLevels()
            settings.setReminderTime(reminder)
            ReminderScheduler.schedule(context.applicationContext, reminder, replace = true)
            onDone()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .padding(20.dp),
    ) {
        LinearProgressIndicator(progress = { (step + 1f) / STEPS }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)))
        Spacer(Modifier.height(20.dp))
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                0 -> {
                    Text("👋", fontSize = 48.sp)
                    Title("Let's set you up")
                    Body("A few quick questions to tailor your habits and workout starting point. Everything stays on your phone.")
                    AppTextField(
                        value = profile.name, onValueChange = { profile = profile.copy(name = it.take(30)) },
                        label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                        supporting = "Optional. Used to greet you.",
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                        onImeAction = { step++ },
                    )
                }
                1 -> {
                    Title("Before you start")
                    Body("Seven yes-or-no questions from the PAR-Q+, the standard check before starting exercise. Only the outcome is kept, on this phone.")
                    ReadinessCheck.QUESTIONS.forEachIndexed { i, q ->
                        Label(q)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            androidx.compose.material3.FilterChip(selected = readiness[i] == false, onClick = { readiness[i] = false }, label = { Text("No") })
                            androidx.compose.material3.FilterChip(selected = readiness[i] == true, onClick = { readiness[i] = true }, label = { Text("Yes") })
                        }
                    }
                    when (ReadinessCheck.outcome(readiness)) {
                        Readiness.CHECK_FIRST -> com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.coral, padding = 12.dp) {
                            Column {
                                Text("Check with a doctor first", fontWeight = FontWeight.Bold)
                                Text("You answered yes to at least one question. Talk to a doctor or physio before you start, and show them this plan. You can still set the app up now.")
                            }
                        }
                        Readiness.CLEAR -> com.nathancameron.habit.ui.theme.Block(com.nathancameron.habit.ui.theme.Blocks.mint, padding = 12.dp) {
                            Column {
                                Text("You're good to start gently", fontWeight = FontWeight.Bold)
                                Text("If your health changes, answer these again in Settings.")
                            }
                        }
                        Readiness.UNANSWERED -> Body("You can skip this, but it only takes a minute.")
                    }
                    Text(ReadinessCheck.NOT_MEDICAL_ADVICE, style = MaterialTheme.typography.bodySmall)
                }
                2 -> {
                    Title("About you")
                    Body("Optional. Stored only on this phone, for future progress tracking. It doesn't change your plan today.")
                    ChipRow(HeightUnit.values().toList(), { it.label }, { it == heightUnit }) { heightUnit = it }
                    RulerPicker(
                        label = "Height",
                        scale = Rulers.height(heightUnit),
                        tick = Rulers.heightTicks(heightCm ?: 175, heightUnit),
                        onTick = { heightCm = Rulers.cmFromTicks(it, heightUnit) },
                        unitStep = if (heightUnit == HeightUnit.FT_IN) 12 else 1,
                        twoPart = heightUnit == HeightUnit.FT_IN,
                    )
                    SetOrSkip(set = heightCm != null, onClear = { heightCm = null })
                    Spacer(Modifier.height(8.dp))
                    ChipRow(WeightUnit.values().toList(), { it.label }, { it == weightUnit }) { weightUnit = it }
                    RulerPicker(
                        label = "Weight",
                        scale = Rulers.weight(weightUnit),
                        tick = Rulers.weightTicks(weightKg ?: 75.0, weightUnit),
                        onTick = { weightKg = Rulers.kgFromTicks(it, weightUnit) },
                        unitStep = when (weightUnit) { WeightUnit.KG -> 2; WeightUnit.ST_LB -> 14; WeightUnit.LB -> 1 },
                        twoPart = weightUnit == WeightUnit.ST_LB,
                    )
                    SetOrSkip(set = weightKg != null, onClear = { weightKg = null })
                    healthImport?.invoke { h, w ->
                        h?.let { heightCm = it }
                        w?.let { weightKg = it }
                    }
                    Label("Gender")
                    ChipRow(Gender.values().toList(), { it.label }, { it == profile.gender }) { profile = profile.copy(gender = it) }
                }
                3 -> {
                    Title("What's your main goal?")
                    Body("This picks your suggested habits. You can change them any time.")
                    Goal.values().forEach { g ->
                        BigOption("${g.emoji}  ${g.label}", g.blurb, selected = profile.goal == g) {
                            if (profile.goal != g) picks = Onboarding.suggestedFor(g).toSet()
                            profile = profile.copy(goal = g)
                        }
                    }
                }
                4 -> {
                    Title("Where are you starting?")
                    Body("Sets your starting level on each exercise, so session one is challenging but doable.")
                    Label("How many proper push-ups can you do right now?")
                    ChipRow(PushupBand.values().toList(), { it.label }, { it == profile.pushups }) { profile = profile.copy(pushups = it) }
                    Label("Training experience")
                    ChipRow(Experience.values().toList(), { it.label }, { it == profile.experience }) { profile = profile.copy(experience = it) }
                    Label("Any joints to look after? (tap all that apply)")
                    ChipRow(Joint.values().toList(), { it.label }, { it in profile.joints }) { j ->
                        profile = profile.copy(joints = if (j in profile.joints) profile.joints - j else profile.joints + j)
                    }
                    Body("Flagged joints keep their exercises on the supported versions until your logs show you're ready.")
                }
                5 -> {
                    Title("Pick your daily habits")
                    Body("Pre-picked for \"${profile.goal.label}\". Fewer is better to start: you can add more later.")
                    Onboarding.SUGGESTIONS.forEach { s -> HabitPick(s, s in picks) { picks = if (s in picks) picks - s else picks + s } }
                }
                else -> {
                    Text("⏰", fontSize = 48.sp)
                    Title("Evening nudge")
                    Body("One reminder a day: tonight's workout, or on Sundays, planning the week. It stays quiet if you've already trained.")
                    TimeField(
                        minuteOfDay = reminder.hour * 60 + reminder.minute,
                        onChange = { m -> reminder = LocalTime.of(m / 60, m % 60) },
                        sheetTitle = "Evening nudge",
                    )
                    Body("Tap the time to change it.")
                    Spacer(Modifier.height(8.dp))
                    Body("You'll start with ${picks.size} habit${if (picks.size == 1) "" else "s"}, daily quests, the word game and your workout plan.")
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (step > 0) TextButton(onClick = { step-- }) { Text("Back") }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { if (step < STEPS - 1) step++ else finish() },
                enabled = !saving,
            ) { Text(if (step < STEPS - 1) "Next" else "Start my plan", fontWeight = FontWeight.Bold) }
        }
    }
}

/** Says whether a ruler's value will be saved, with a way to skip it again. */
@Composable
private fun SetOrSkip(set: Boolean, onClear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (set) "Saved with your profile" else "Not set. Drag the ruler or tap the number to set it.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (set) TextButton(onClick = onClear) { Text("Skip") }
    }
}

@Composable
private fun Title(text: String) =
    Text(text, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black)

@Composable
private fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)

@Composable
private fun <T> ChipRow(items: List<T>, label: (T) -> String, selected: (T) -> Boolean, onClick: (T) -> Unit) {
    // Two per row so long labels never run off a phone screen.
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { item ->
                    FilterChip(selected = selected(item), onClick = { onClick(item) }, label = { Text(label(item)) })
                }
            }
        }
    }
}

@Composable
private fun BigOption(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant)
            .border(2.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant, shape)
            .clickable(onClick = onClick)
            .padding(16.dp),
    ) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text(subtitle, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun HabitPick(s: HabitSuggestion, checked: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onToggle).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Text(s.emoji, fontSize = 22.sp)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(s.name, fontWeight = FontWeight.SemiBold)
            TierLabel(s.tier)
        }
    }
}
