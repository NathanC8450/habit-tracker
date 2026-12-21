package com.nathancameron.habit.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Icons the core Material set doesn't have. 24dp, filled, drawn on the same grid. */
object AppIcons {
    /** Three rising bars. */
    val Progress: ImageVector by lazy {
        ImageVector.Builder("Progress", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                moveTo(4f, 13f); lineTo(8f, 13f); lineTo(8f, 20f); lineTo(4f, 20f); close()
                moveTo(10f, 8f); lineTo(14f, 8f); lineTo(14f, 20f); lineTo(10f, 20f); close()
                moveTo(16f, 3f); lineTo(20f, 3f); lineTo(20f, 20f); lineTo(16f, 20f); close()
            }
        }.build()
    }
}
