package com.nathancameron.habit.ui.onboarding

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
import androidx.compose.ui.text.input.KeyboardType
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
import com.nathancameron.habit.reminders.ReminderScheduler
import com.nathancameron.habit.ui.game.TierLabel
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private const val STEPS = 6

/**
 * Six short steps: name → about you (optional) → goal → fitness → habits → reminder.
 * What each answer changes is said on screen, so nothing is asked "just because".
 */
@Composable
fun OnboardingScreen(
    initial: Profile?,
    game: GameService,
    workout: WorkoutService,
    settings: SettingsRepository,
    onDone: () -> Unit,
) {
    var step by remember { mutableIntStateOf(0) }
    var profile by remember { mutableStateOf(initial ?: Profile()) }
    val (defaultH, defaultW) = remember { Units.defaultsFor(java.util.Locale.getDefault().country) }
    var heightUnit by remember { mutableStateOf(initial?.heightUnit ?: defaultH) }
    var weightUnit by remember { mutableStateOf(initial?.weightUnit ?: defaultW) }
    // Each unit keeps its own text, pre-filled from any saved value so switching units shows a conversion.
    val savedCm = initial?.heightCm
    val savedKg = initial?.weightKg
    var cm by remember { mutableStateOf(savedCm?.toString() ?: "") }
    var feet by remember { mutableStateOf(savedCm?.let { Units.ftInFromCm(it).first.toString() } ?: "") }
    var inches by remember { mutableStateOf(savedCm?.let { Units.ftInFromCm(it).second.toString() } ?: "") }
    var kg by remember { mutableStateOf(savedKg?.let { Units.round1(it).toString() } ?: "") }
    var stone by remember { mutableStateOf(savedKg?.let { Units.stLbFromKg(it).first.toString() } ?: "") }
    var stoneLb by remember { mutableStateOf(savedKg?.let { Units.stLbFromKg(it).second.toString() } ?: "") }
    var lb by remember { mutableStateOf(savedKg?.let { Units.lbFromKg(it).toString() } ?: "") }

    fun heightCm(): Int? = when (heightUnit) {
        HeightUnit.CM -> cm.toIntOrNull()
        HeightUnit.FT_IN -> feet.toIntOrNull()?.let { f -> Units.cmFromFtIn(f, inches.toIntOrNull() ?: 0) }
    }?.takeIf { it in 50..260 }

    fun weightKg(): Double? = when (weightUnit) {
        WeightUnit.KG -> kg.replace(',', '.').toDoubleOrNull()?.let(Units::round1)
        WeightUnit.ST_LB -> stone.toIntOrNull()?.let { st -> Units.kgFromStLb(st, stoneLb.toDoubleOrNull() ?: 0.0) }
        WeightUnit.LB -> lb.toDoubleOrNull()?.let(Units::kgFromLb)
    }?.takeIf { it in 20.0..350.0 }
    var picks by remember { mutableStateOf(Onboarding.suggestedFor(profile.goal).toSet()) }
    var reminder by remember { mutableStateOf(SettingsRepository.DEFAULT_REMINDER) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun finish() {
        if (saving) return
        saving = true
        val final = profile.copy(heightCm = heightCm(), weightKg = weightKg(), heightUnit = heightUnit, weightUnit = weightUnit)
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
                        label = { Text("What should we call you?") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
                1 -> {
                    Title("About you")
                    Body("Optional. Stored only on this phone, for future progress tracking. It doesn't change your plan today.")
                    Label("Height")
                    ChipRow(HeightUnit.values().toList(), { it.label }, { it == heightUnit }) { heightUnit = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (heightUnit) {
                            HeightUnit.CM -> NumberField(cm, { cm = it.take(3) }, "Height", "cm", Modifier.weight(1f))
                            HeightUnit.FT_IN -> {
                                NumberField(feet, { feet = it.take(1) }, "Feet", "ft", Modifier.weight(1f))
                                NumberField(inches, { v -> inches = v.take(2).let { if ((it.toIntOrNull() ?: 0) > 11) "11" else it } }, "Inches", "in", Modifier.weight(1f))
                            }
                        }
                    }
                    Label("Weight")
                    ChipRow(WeightUnit.values().toList(), { it.label }, { it == weightUnit }) { weightUnit = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (weightUnit) {
                            WeightUnit.KG -> NumberField(kg, { kg = it.take(5) }, "Weight", "kg", Modifier.weight(1f), decimal = true)
                            WeightUnit.ST_LB -> {
                                NumberField(stone, { stone = it.take(2) }, "Stone", "st", Modifier.weight(1f))
                                NumberField(stoneLb, { v -> stoneLb = v.take(2).let { if ((it.toIntOrNull() ?: 0) > 13) "13" else it } }, "Pounds", "lb", Modifier.weight(1f))
                            }
                            WeightUnit.LB -> NumberField(lb, { lb = it.take(3) }, "Weight", "lb", Modifier.weight(1f))
                        }
                    }
                    val h = heightCm()
                    val w = weightKg()
                    if (h != null || w != null) {
                        Body(listOfNotNull(
                            h?.let { "Height " + Units.formatHeight(it, if (heightUnit == HeightUnit.CM) HeightUnit.FT_IN else HeightUnit.CM) },
                            w?.let { "Weight " + Units.formatWeight(it, if (weightUnit == WeightUnit.KG) WeightUnit.ST_LB else WeightUnit.KG) },
                        ).joinToString("  ·  "))
                    }
                    Label("Gender")
                    ChipRow(Gender.values().toList(), { it.label }, { it == profile.gender }) { profile = profile.copy(gender = it) }
                }
                2 -> {
                    Title("What's your main goal?")
                    Body("This picks your suggested habits. You can change them any time.")
                    Goal.values().forEach { g ->
                        BigOption("${g.emoji}  ${g.label}", g.blurb, selected = profile.goal == g) {
                            if (profile.goal != g) picks = Onboarding.suggestedFor(g).toSet()
                            profile = profile.copy(goal = g)
                        }
                    }
                }
                3 -> {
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
                4 -> {
                    Title("Pick your daily habits")
                    Body("Pre-picked for \"${profile.goal.label}\". Fewer is better to start: you can add more later.")
                    Onboarding.SUGGESTIONS.forEach { s -> HabitPick(s, s in picks) { picks = if (s in picks) picks - s else picks + s } }
                }
                else -> {
                    Text("⏰", fontSize = 48.sp)
                    Title("Evening nudge")
                    Body("One reminder a day: tonight's workout, or on Sundays, planning the week. It stays quiet if you've already trained.")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        FilledTonalButton(onClick = { reminder = reminder.minusMinutes(15) }) { Text("−15m") }
                        Text(reminder.format(DateTimeFormatter.ofPattern("HH:mm")), fontSize = 34.sp, fontWeight = FontWeight.Black)
                        FilledTonalButton(onClick = { reminder = reminder.plusMinutes(15) }) { Text("+15m") }
                    }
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
            ) { Text(if (step < STEPS - 1) "Next" else "Let's go 🚀", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun NumberField(value: String, onChange: (String) -> Unit, label: String, suffix: String, modifier: Modifier, decimal: Boolean = false) {
    AppTextField(
        value = value,
        onValueChange = { raw -> onChange(raw.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }) },
        label = { Text(label) },
        suffix = { Text(suffix) },
        singleLine = true,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
    )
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
