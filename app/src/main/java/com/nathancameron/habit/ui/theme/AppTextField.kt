package com.nathancameron.habit.ui.theme

import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction

/**
 * The app's text field: solid fill, dark border and label, so it stands out on tinted sections and
 * in dialogs (unfocused border ≈10:1 against the fill, typed text ≈17:1).
 *
 * Every field states a keyboard type and a keyboard action (design system: Inputs). Single-line
 * fields default to Done; pass [onImeAction] to make Done (or Next) do something.
 * [error] replaces [supporting] when set, and turns the border red.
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
    supporting: String? = null,
    error: String? = null,
    onImeAction: (() -> Unit)? = null,
) {
    val c = MaterialTheme.colorScheme
    val options = if (singleLine && keyboardOptions.imeAction == ImeAction.Default) {
        keyboardOptions.copy(imeAction = ImeAction.Done)
    } else keyboardOptions
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        label = label,
        singleLine = singleLine,
        minLines = minLines,
        keyboardOptions = options,
        keyboardActions = if (onImeAction == null) KeyboardActions.Default else KeyboardActions(
            onDone = { onImeAction() }, onNext = { onImeAction() }, onGo = { onImeAction() }, onSearch = { onImeAction() },
        ),
        suffix = suffix,
        isError = error != null,
        supportingText = (error ?: supporting)?.let { msg -> { Text(msg) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = c.onSurface,
            unfocusedTextColor = c.onSurface,
            focusedContainerColor = c.surface,
            unfocusedContainerColor = c.surface,
            errorContainerColor = c.surface,
            focusedBorderColor = c.primary,
            unfocusedBorderColor = c.onSurfaceVariant,
            focusedLabelColor = c.primary,
            unfocusedLabelColor = c.onSurfaceVariant,
            focusedSupportingTextColor = c.onSurfaceVariant,
            unfocusedSupportingTextColor = c.onSurfaceVariant,
            focusedSuffixColor = c.onSurfaceVariant,
            unfocusedSuffixColor = c.onSurfaceVariant,
            cursorColor = c.primary,
        ),
    )
}
