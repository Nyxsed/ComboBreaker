package ru.nyxsed.combobreaker.core.designsystem.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.nyxsed.combobreaker.core.designsystem.theme.tokens

/*
 * The inputs of the app, with the theme's shapes and its colors of chosen, focused and disabled
 * states.
 */

@Composable
private fun fieldColors() = MaterialTheme.tokens.let { tokens ->
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.colors.primary,
        unfocusedBorderColor = tokens.colors.border,
        disabledBorderColor = tokens.colors.disabledContainer,
        disabledTextColor = tokens.colors.textDisabled,
        disabledLabelColor = tokens.colors.textDisabled,
        focusedContainerColor = tokens.colors.surface,
        unfocusedContainerColor = tokens.colors.surface,
        disabledContainerColor = tokens.colors.surface,
        errorContainerColor = tokens.colors.surface,
    )
}

/** A text field. A wrong value is marked by an icon too, not only by color. */
@Composable
fun ThemedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle,
        label = label,
        placeholder = placeholder,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon ?: if (isError) {
            { Icon(Icons.Filled.Warning, contentDescription = null) }
        } else {
            null
        },
        supportingText = supportingText,
        isError = isError,
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        shape = MaterialTheme.tokens.shapes.field,
        colors = fieldColors(),
    )
}

/** A one-line search with a button that clears it. */
@Composable
fun ThemedSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    clearDescription: String,
    modifier: Modifier = Modifier,
) {
    ThemedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text(placeholder) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            {
                ThemedIconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Clear, contentDescription = clearDescription)
                }
            }
        },
    )
}

/** A read-only field that opens a list of choices. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ThemedDropdown(
    selected: T,
    options: List<T>,
    label: String,
    optionLabel: @Composable (T) -> String,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = modifier,
    ) {
        ThemedTextField(
            value = optionLabel(selected),
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(optionLabel(option)) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    },
                    // The chosen entry is marked by a sign, not only by color.
                    trailingIcon = if (option == selected) {
                        { Icon(Icons.Filled.Check, contentDescription = null) }
                    } else {
                        null
                    },
                )
            }
        }
    }
}

@Composable
fun ThemedCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = MaterialTheme.tokens
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = CheckboxDefaults.colors(
            checkedColor = tokens.colors.primary,
            checkmarkColor = tokens.colors.onPrimary,
            uncheckedColor = tokens.colors.textSecondary,
            disabledCheckedColor = tokens.colors.textDisabled,
            disabledUncheckedColor = tokens.colors.textDisabled,
        ),
    )
}

@Composable
fun ThemedRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = MaterialTheme.tokens
    RadioButton(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        colors = RadioButtonDefaults.colors(
            selectedColor = tokens.colors.primary,
            unselectedColor = tokens.colors.textSecondary,
            disabledSelectedColor = tokens.colors.textDisabled,
            disabledUnselectedColor = tokens.colors.textDisabled,
        ),
    )
}

@Composable
fun ThemedSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = MaterialTheme.tokens
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = tokens.colors.primary,
            checkedThumbColor = tokens.colors.onPrimary,
            uncheckedTrackColor = tokens.colors.surfaceVariant,
            uncheckedThumbColor = tokens.colors.textSecondary,
            uncheckedBorderColor = tokens.colors.textSecondary,
        ),
    )
}

/** One choice of a few, all visible. The chosen one has a check mark besides its color. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> ThemedSegmentedControl(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: (T) -> String? = { null },
) {
    val tokens = MaterialTheme.tokens
    SingleChoiceSegmentedButtonRow(
        modifier
            .fillMaxWidth()
            .selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == selected,
                onClick = { onSelected(option) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size, tokens.shapes.chip),
                enabled = enabled,
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = tokens.colors.selected,
                    activeContentColor = tokens.colors.onSelected,
                    activeBorderColor = tokens.effects.selectedBorder,
                    inactiveContainerColor = tokens.colors.surface,
                    inactiveContentColor = tokens.colors.textPrimary,
                    inactiveBorderColor = tokens.colors.border,
                ),
                modifier = Modifier
                    .heightIn(min = 44.dp)
                    .then(testTag(option)?.let { Modifier.testTag(it) } ?: Modifier),
            ) {
                // Labels of different length keep one line, so all segments stay the same height.
                Text(
                    label(option),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 10.sp,
                        maxFontSize = LocalTextStyle.current.fontSize,
                    ),
                )
            }
        }
    }
}

/** A filter that can be switched on; when on it shows a check mark. */
@Composable
fun ThemedFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tokens = MaterialTheme.tokens
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        enabled = enabled,
        shape = tokens.shapes.chip,
        leadingIcon = if (selected) {
            { Icon(Icons.Filled.Check, contentDescription = null) }
        } else {
            null
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = tokens.colors.surface,
            labelColor = tokens.colors.textPrimary,
            selectedContainerColor = tokens.colors.selected,
            selectedLabelColor = tokens.colors.onSelected,
            selectedLeadingIconColor = tokens.colors.onSelected,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = tokens.colors.border,
            selectedBorderColor = tokens.effects.selectedBorder,
            selectedBorderWidth = tokens.shapes.borderWidth,
            borderWidth = tokens.shapes.borderWidth,
        ),
    )
}
