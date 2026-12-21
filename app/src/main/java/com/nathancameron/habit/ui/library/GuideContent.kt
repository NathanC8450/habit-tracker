package com.nathancameron.habit.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nathancameron.habit.domain.workout.ExerciseGuide

/** Steps, dos and don'ts and video/article links. Shared by the library and the workout screen. */
@Composable
fun GuideContent(guide: ExerciseGuide, compact: Boolean = false) {
    val uri = LocalUriHandler.current
    val body = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 6.dp)) {
        Text("How to do it", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        guide.steps.forEachIndexed { i, step -> Text("${i + 1}. $step", style = body) }
        Spacer(Modifier.height(4.dp))
        Text("Do", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        guide.dos.forEach { Text("✅ $it", style = body) }
        Spacer(Modifier.height(4.dp))
        Text("Don't", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        guide.donts.forEach { Text("❌ $it", style = body) }
        Spacer(Modifier.height(4.dp))
        Row {
            OutlinedButton(onClick = { uri.openUri(guide.youtubeUrl) }) { Text("▶ Watch on YouTube") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { uri.openUri(guide.wikiHowUrl) }) { Text("Read on wikiHow") }
        }
    }
}
