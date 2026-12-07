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
import androidx.compose.material3.OutlinedTextField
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
    var height by remember { mutableStateOf(initial?.heightCm?.toString() ?: "") }
    var weight by remember { mutableStateOf(initial?.weightKg?.toString() ?: "") }
    var picks by remember { mutableStateOf(Onboarding.suggestedFor(profile.goal).toSet()) }
    var reminder by remember { mutableStateOf(SettingsRepository.DEFAULT_REMINDER) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun finish() {
        if (saving) return
        saving = true
        val final = profile.copy(heightCm = height.toIntOrNull(), weightKg = weight.toIntOrNull())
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
                    OutlinedTextField(
                        value = profile.name, onValueChange = { profile = profile.copy(name = it.take(30)) },
                        label = { Text("What should we call you?") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                }
                1 -> {
                    Title("About you")
                    Body("Optional. Stored only on this phone, for future progress tracking. It doesn't change your plan today.")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = height, onValueChange = { height = it.filter(Char::isDigit).take(3) },
                            label = { Text("Height (cm)") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        OutlinedTextField(
                            value = weight, onValueChange = { weight = it.filter(Char::isDigit).take(3) },
                            label = { Text("Weight (kg)") }, singleLine = true, modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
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
