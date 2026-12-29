package com.nathancameron.habit.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nathancameron.habit.domain.workout.Lesson
import com.nathancameron.habit.ui.theme.Block
import com.nathancameron.habit.ui.theme.Blocks
import com.nathancameron.habit.ui.theme.mutedText

/** One lesson in the library list: title and one-line summary, read as a single button. */
@Composable
fun LessonRow(lesson: Lesson, onOpen: () -> Unit) {
    Block(
        Blocks.neutral, padding = 0.dp,
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Read", onClick = onOpen),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp).semantics(mergeDescendants = true) {}) {
            Text(lesson.title, fontWeight = FontWeight.Bold)
            Text(lesson.summary, style = MaterialTheme.typography.bodySmall, color = mutedText)
        }
    }
}

@Composable
fun LessonDetail(lesson: Lesson, modifier: Modifier, onBack: () -> Unit) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TextButton(onClick = onBack, contentPadding = PaddingValues(0.dp)) { Text("← Back") }
            Text(
                lesson.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black,
                modifier = Modifier.semantics { heading() },
            )
            Text(lesson.summary, style = MaterialTheme.typography.titleSmall)
        }
        items(lesson.paragraphs) { Text(it, style = MaterialTheme.typography.bodyLarge) }
        item { Text("Based on: ${lesson.source}", style = MaterialTheme.typography.bodySmall, color = mutedText) }
    }
}
