package com.nathancameron.habit.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nathancameron.habit.domain.GameService
import com.nathancameron.habit.domain.game.Joint
import com.nathancameron.habit.domain.game.Onboarding
import com.nathancameron.habit.domain.game.Profile
import com.nathancameron.habit.domain.game.Readiness
import com.nathancameron.habit.domain.game.ReadinessCheck
import com.nathancameron.habit.domain.workout.Program
import com.nathancameron.habit.ui.session.formatKg
import com.nathancameron.habit.ui.theme.Block
import com.nathancameron.habit.ui.theme.Blocks
import com.nathancameron.habit.ui.theme.mutedText
import kotlinx.coroutines.launch

/** Dumbbell weights people commonly own, per dumbbell. */
val COMMON_DUMBBELLS = listOf(1.0, 2.0, 2.5, 3.0, 4.0, 5.0, 6.0, 7.5, 8.0, 10.0, 12.0, 12.5, 14.0, 15.0, 16.0, 17.5, 20.0, 22.5, 25.0)

/**
 * Limitations and kit: joints to look after, the dumbbells you own, and the readiness check.
 * Changes apply to the next workout you plan; your progress so far is never rewritten.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LimitationsCard(game: GameService) {
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf<Profile?>(null) }
    val loaded by produceState<Profile?>(null) { value = game.profile() ?: Profile() }
    val p = profile ?: loaded ?: return
    var asking by remember { mutableStateOf(false) }

    fun save(next: Profile) {
        profile = next
        scope.launch { game.saveProfile(next) }
    }

    Block(Blocks.neutral, padding = 0.dp) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Limitations and kit", fontWeight = FontWeight.Bold)
            Text("Joints to look after", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Joint.values().forEach { j ->
                    FilterChip(
                        selected = j in p.joints,
                        onClick = { save(p.copy(joints = if (j in p.joints) p.joints - j else p.joints + j)) },
                        label = { Text(j.label) },
                    )
                }
            }
            val affected = p.joints.flatMap { Onboarding.sensitiveTo(it) }.distinct().mapNotNull { Program.exercises[it]?.name }
            Text(
                if (affected.isEmpty()) "Flag a joint and the exercises that load it get a caution and gentler cues."
                else "Extra care on: ${affected.joinToString(", ")}. Each one shows a caution in your workout.",
                style = MaterialTheme.typography.bodySmall, color = mutedText,
            )

            Text("Dumbbells you own (per dumbbell)", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                COMMON_DUMBBELLS.forEach { kg ->
                    FilterChip(
                        selected = kg in p.dumbbellsKg,
                        onClick = {
                            val next = if (kg in p.dumbbellsKg) p.dumbbellsKg - kg else (p.dumbbellsKg + kg).sorted()
                            save(p.copy(dumbbellsKg = next))
                        },
                        label = { Text("${formatKg(kg)} kg") },
                    )
                }
            }
            Text(
                "Suggested weights snap to these, so you're never told to lift 7 kg when you have 6 and 8.",
                style = MaterialTheme.typography.bodySmall, color = mutedText,
            )

            Text("Readiness check", style = MaterialTheme.typography.labelLarge)
            Text(
                when (p.readiness) {
                    Readiness.CLEAR -> "Done: no flags. Answer again if your health changes."
                    Readiness.CHECK_FIRST -> "You answered yes to a question. Check with a doctor or physio before hard training."
                    Readiness.UNANSWERED -> "Not answered yet. Seven yes-or-no questions, about a minute."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = { asking = true }) { Text(if (p.readiness == Readiness.UNANSWERED) "Answer the questions" else "Answer again") }
            Text(ReadinessCheck.NOT_MEDICAL_ADVICE, style = MaterialTheme.typography.bodySmall, color = mutedText)
        }
    }

    if (asking) {
        val answers = remember { mutableStateListOf<Boolean?>().apply { addAll(List(ReadinessCheck.QUESTIONS.size) { null }) } }
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text("Readiness check") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReadinessCheck.QUESTIONS.forEachIndexed { i, q ->
                        Text(q, style = MaterialTheme.typography.bodyMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(selected = answers[i] == false, onClick = { answers[i] = false }, label = { Text("No") })
                            FilterChip(selected = answers[i] == true, onClick = { answers[i] = true }, label = { Text("Yes") })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = ReadinessCheck.outcome(answers) != Readiness.UNANSWERED,
                    onClick = { save(p.copy(readiness = ReadinessCheck.outcome(answers))); asking = false },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
        )
    }
}
