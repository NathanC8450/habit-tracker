package com.nathancameron.habit.ui.theme

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * The app's text field: solid fill, dark border and label, so it stands out on tinted cards and
 * in dialogs (unfocused border ≈10:1 against the fill, typed text ≈17:1).
 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: (@Composable () -> Unit)? = null,
    singleLine: Boolean = false,
    minLines: Int = 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    suffix: (@Composable () -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = keyboardOptions,
        suffix = suffix,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = c.onSurface,
            unfocusedTextColor = c.onSurface,
            focusedContainerColor = c.surface,
            unfocusedContainerColor = c.surface,
            focusedBorderColor = c.primary,
            unfocusedBorderColor = c.onSurfaceVariant,
            focusedLabelColor = c.primary,
            unfocusedLabelColor = c.onSurfaceVariant,
            cursorColor = c.primary,
        ),
    )
}
