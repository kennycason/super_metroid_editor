package com.supermetroid.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
internal fun PropertyRow(
    label: String,
    value: String,
    onNavigateToAsm: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(100.dp))
        Text(value, fontSize = ROOM_INFO_BODY_FONT_SIZE, modifier = Modifier.weight(1f))
        if (onNavigateToAsm != null) {
            Text(
                "ASM",
                fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onNavigateToAsm).padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

@Composable
internal fun RoomNameRow(name: String, onRename: (String) -> Unit) {
    val focus = LocalFocusManager.current
    var original by remember { mutableStateOf(name) }
    var draft by remember { mutableStateOf<String?>(null) }
    val blank = draft?.isBlank() == true
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Room Name", fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(100.dp))
        BasicTextField(
            value = draft ?: name,
            onValueChange = { input ->
                val text = input.lineSequence().joinToString(" ")
                draft = text
                // Save shortcuts see the current name even while typing. Never persist an empty label.
                onRename(text.ifBlank { original })
            },
            singleLine = true,
            textStyle = TextStyle(fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.weight(1f)
                .onFocusChanged { if (it.isFocused) original = name else draft = null }
                .onPreviewKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (event.key) {
                        Key.Escape -> onRename(original)
                        Key.Enter, Key.NumPadEnter -> Unit
                        else -> return@onPreviewKeyEvent false
                    }
                    focus.clearFocus()
                    true
                }
                .semantics { contentDescription = "Room Name" }
                .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 4.dp, vertical = 3.dp),
        )
    }
    if (blank) {
        Text("Enter a room name.", fontSize = ROOM_INFO_CAPTION_FONT_SIZE, color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(start = 100.dp))
    }
}

@Composable
internal fun EditableHexRow(
    label: String,
    value: Int,
    byteCount: Int,
    suffix: String = "",
    live: Boolean = false,
    onValueChange: (Int) -> Unit,
) = EditableNumberRow(
    label, value, 0..((1 shl (byteCount * 8)) - 1),
    initialRadix = NumberRadix.HEX, hexDigits = byteCount * 2, suffix = suffix, live = live,
    onValueChange = onValueChange,
)

@Composable
internal fun EditableIntRow(
    label: String,
    value: Int,
    min: Int,
    max: Int,
    suffix: String = "",
    live: Boolean = false,
    onValueChange: (Int) -> Unit,
) = EditableNumberRow(label, value, min..max, suffix = suffix, live = live, onValueChange = onValueChange)

internal enum class NumberRadix(val base: Int, val prefix: String) {
    DEC(10, ""),
    HEX(16, "$"),
    BIN(2, "%"),
}

private fun String.signLength() = if (startsWith('-') || startsWith('+')) 1 else 0

private fun explicitNumberPrefix(digits: String): Pair<NumberRadix, Int>? = when {
    digits.startsWith('$') -> NumberRadix.HEX to 1
    digits.startsWith("0x", ignoreCase = true) -> NumberRadix.HEX to 2
    digits.startsWith('%') -> NumberRadix.BIN to 1
    digits.startsWith("0b", ignoreCase = true) -> NumberRadix.BIN to 2
    else -> null
}

internal fun parseFlexibleInt(text: String, radix: NumberRadix = NumberRadix.DEC): Int? {
    val input = text.trim()
    val sign = input.take(input.signLength())
    val digits = input.drop(sign.length)
    val (inputRadix, prefixLength) = explicitNumberPrefix(digits) ?: (radix to 0)
    return (sign + digits.drop(prefixLength)).toIntOrNull(inputRadix.base)
}

internal fun parseNumberInput(text: String, radix: NumberRadix, decimalPlaces: Int = 0): Int? {
    val input = text.trim()
    val unsigned = input.drop(input.signLength())
    if (decimalPlaces == 0 || radix != NumberRadix.DEC || explicitNumberPrefix(unsigned) != null) {
        return parseFlexibleInt(input, radix)
    }
    if (!input.matches(Regex("[+-]?(?:[0-9]+|[0-9]*\\.[0-9]{1,$decimalPlaces})"))) return null
    val parts = unsigned.split('.')
    val scale = (1..decimalPlaces).fold(1L) { n, _ -> n * 10 }
    val whole = parts[0].ifEmpty { "0" }.toLongOrNull() ?: return null
    if (whole > Int.MAX_VALUE.toLong() + 1) return null
    val fraction = parts.getOrNull(1)?.padEnd(decimalPlaces, '0')?.toLongOrNull() ?: 0
    val value = (whole * scale + fraction) * if (input.startsWith('-')) -1 else 1
    return value.takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }?.toInt()
}

private fun formatNumber(value: Int, radix: NumberRadix, hexDigits: Int, decimalPlaces: Int = 0): String {
    if (radix == NumberRadix.DEC) {
        if (decimalPlaces == 0) return value.toString()
        val magnitude = kotlin.math.abs(value.toLong()).toString().padStart(decimalPlaces + 1, '0')
        return (if (value < 0) "-" else "") +
            (magnitude.dropLast(decimalPlaces) + "." + magnitude.takeLast(decimalPlaces)).trimEnd('0').trimEnd('.')
    }
    val sign = if (value < 0) "-" else ""
    val magnitude = kotlin.math.abs(value.toLong()).toString(radix.base)
    val digits = if (radix == NumberRadix.HEX) magnitude.uppercase().padStart(hexDigits, '0') else magnitude
    return "$sign${radix.prefix}$digits"
}

/** Keep the marker in the literal used for parsing, but outside the editable digits. */
private class NumberPrefixTransformation(private val prefix: String) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val sign = text.text.signLength()
        val shown = text.text.replaceRange(sign, sign, prefix)
        return TransformedText(AnnotatedString(shown), object : OffsetMapping {
            override fun originalToTransformed(offset: Int) = if (offset < sign) offset else offset + 1
            override fun transformedToOriginal(offset: Int) = if (offset <= sign) offset else offset - 1
        })
    }
}

private fun NumberRadix.editLiteral(input: String, keepHexDigits: Boolean, signed: Boolean): String {
    if (this == NumberRadix.DEC || input != input.trim() || (!signed && input.startsWith('-'))) return input
    val sign = input.signLength()
    val digits = input.drop(sign)
    // 0B is a valid hex byte. Only interpret a complete binary literal as a base override.
    val hexDigits = this == NumberRadix.HEX && digits.startsWith("0b", ignoreCase = true) &&
        (keepHexDigits || digits.length == 2 || digits.drop(2).any { it != '0' && it != '1' })
    if (!hexDigits && explicitNumberPrefix(digits) != null) return input
    return input.replaceRange(sign, sign, prefix)
}

private data class NumberDraft(val text: String, val modelValue: Int, val radix: NumberRadix)

internal val LocalInvalidNumberInputs = compositionLocalOf<SnapshotStateMap<Any, Unit>?> { null }

internal val COMPACT_NUMBER_FIELD_WIDTH = 196.dp

/** Compact form of the shared input for numeric table cells and patch controls. */
@Composable
internal fun EditableNumberField(
    label: String,
    value: Int,
    range: IntRange,
    modifier: Modifier = Modifier,
    inputModifier: Modifier = Modifier,
    enabled: Boolean = true,
    initialRadix: NumberRadix = NumberRadix.DEC,
    decimalPlaces: Int = 0,
    displayOverride: String? = null,
    onValueChange: (Int) -> Unit,
) = EditableNumberRow(label, value, range, initialRadix = initialRadix, live = true,
    modifier = modifier, inputModifier = inputModifier, enabled = enabled, compact = true,
    decimalPlaces = decimalPlaces, displayOverride = displayOverride, onValueChange = onValueChange)

@Composable
internal fun EditableNumberRow(
    label: String,
    value: Int,
    range: IntRange,
    initialRadix: NumberRadix = NumberRadix.DEC,
    hexDigits: Int = range.last.toString(16).length,
    suffix: String = "",
    live: Boolean = false,
    valueMixed: Boolean = false,
    labelWidth: Dp = 100.dp,
    modifier: Modifier = Modifier,
    inputModifier: Modifier = Modifier,
    enabled: Boolean = true,
    compact: Boolean = false,
    decimalPlaces: Int = 0,
    displayOverride: String? = null,
    onValueChange: (Int) -> Unit,
) {
    require(decimalPlaces in 0..6)
    fun format(number: Int, base: NumberRadix) = formatNumber(number, base, hexDigits, decimalPlaces)
    var radix by remember(label, initialRadix) { mutableStateOf(initialRadix) }
    var draft by remember(label) { mutableStateOf<NumberDraft?>(null) }
    var editing by remember(label) { mutableStateOf(false) }
    var focused by remember(label) { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Updates from other controls, such as the event picker, replace the draft.
    val activeDraft = draft?.takeIf { it.modelValue == value }
    if (draft != null && activeDraft == null) SideEffect { draft = null }
    val text = displayOverride ?: activeDraft?.text ?: if (valueMixed) "" else format(value, radix)
    val parsed = parseNumberInput(text, activeDraft?.radix ?: radix, decimalPlaces)
    val validValue = parsed?.takeIf { it in range }
    val invalid = enabled && (live || editing) && validValue == null && (!valueMixed || activeDraft != null)
    val errors = LocalInvalidNumberInputs.current
    val field = remember { Any() }
    if (invalid && errors != null) DisposableEffect(errors, field) {
        errors[field] = Unit
        onDispose { errors.remove(field) }
    }

    val finish = {
        if (validValue != null) {
            if (!live && (validValue != value || valueMixed)) onValueChange(validValue)
            draft = null
            editing = false
            focusManager.clearFocus()
        }
    }

    val changeRadix: (NumberRadix) -> Unit = { selected ->
        if (radix != selected) {
            if (activeDraft != null && parsed != null) {
                draft = NumberDraft(format(parsed, selected), value, selected)
            } else if (activeDraft?.text == radix.prefix) {
                draft = NumberDraft(selected.prefix, value, selected)
            }
            radix = selected
        }
    }
    Column(modifier.fillMaxWidth().padding(vertical = 1.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!compact) Text(
                label,
                fontSize = ROOM_INFO_BODY_FONT_SIZE,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(labelWidth),
            )
            if (live || editing) {
                if (!live) LaunchedEffect(Unit) { focus.requestFocus() }
                val textColor = if (invalid) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                val sign = text.signLength()
                val showPrefix = radix != NumberRadix.DEC && displayOverride == null && text.startsWith(radix.prefix, sign)
                val digits = if (showPrefix) text.removeRange(sign, sign + 1) else text
                var fieldState by remember(label, radix) { mutableStateOf(TextFieldValue()) }
                val fieldValue = fieldState.copy(text = digits)
                BasicTextField(
                    value = fieldValue,
                    visualTransformation = if (showPrefix) remember(radix) { NumberPrefixTransformation(radix.prefix) }
                        else VisualTransformation.None,
                    onValueChange = { next ->
                        fieldState = next
                        if (next.text == digits) return@BasicTextField
                        // Editing the last digit of $0B10 keeps the B. Replacing the entire
                        // value with 0B11 instead pastes an explicitly binary literal.
                        val keepHexDigits = showPrefix && fieldValue.selection.min >= sign + 2 &&
                            digits.startsWith("0b", sign, ignoreCase = true)
                        val literal = radix.editLiteral(next.text, keepHexDigits, signed = range.first < 0)
                        val number = parseNumberInput(literal, radix, decimalPlaces)?.takeIf { it in range }
                        draft = NumberDraft(literal, if (live && number != null) number else value, radix)
                        if (live && number != null && (number != value || valueMixed)) onValueChange(number)
                    },
                    enabled = enabled,
                    singleLine = true,
                    textStyle = TextStyle(fontSize = ROOM_INFO_BODY_FONT_SIZE, color = textColor),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    decorationBox = { inner ->
                        Box {
                            if (valueMixed && activeDraft == null) Text("Mixed",
                                fontSize = ROOM_INFO_BODY_FONT_SIZE, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            inner()
                        }
                    },
                    modifier = Modifier.weight(1f).then(inputModifier).focusRequester(focus).onFocusChanged { state ->
                        if (focused && !state.isFocused && live && !invalid) draft = null
                        focused = state.isFocused
                    }.onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                            finish()
                            true
                        } else false
                    }.semantics { contentDescription = label }
                        .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.extraSmall)
                        .padding(horizontal = 4.dp, vertical = 3.dp),
                )
                if (!live) {
                    TextButton(
                        onClick = finish,
                        enabled = !invalid,
                        modifier = Modifier.height(20.dp),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    ) { Text("OK", fontSize = ROOM_INFO_COMPACT_FONT_SIZE) }
                } else if (suffix.isNotBlank()) {
                    Text(suffix, fontSize = ROOM_INFO_COMPACT_FONT_SIZE, modifier = Modifier.padding(start = 4.dp))
                }
            } else {
                Text(
                    if (valueMixed) "Mixed" else "$text$suffix", fontSize = ROOM_INFO_BODY_FONT_SIZE,
                    modifier = Modifier.weight(1f).clickable(enabled = enabled) { editing = true },
                )
            }
            NumberRadixToggle(label, radix, Modifier.padding(start = 6.dp), enabled = enabled, compact = compact, onSelect = changeRadix)
        }
        if (invalid) {
            Text(
                "Enter a number from ${format(range.first, radix)} to ${format(range.last, radix)}.",
                color = MaterialTheme.colorScheme.error,
                fontSize = ROOM_INFO_CAPTION_FONT_SIZE,
                modifier = Modifier.padding(start = if (compact) 0.dp else labelWidth),
            )
        }
    }
}

@Composable
private fun NumberRadixToggle(label: String, radix: NumberRadix, modifier: Modifier = Modifier, enabled: Boolean = true,
    compact: Boolean = false, onSelect: (NumberRadix) -> Unit) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.extraSmall, color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(Modifier.selectableGroup()) {
            for (option in NumberRadix.entries) {
                val selected = radix == option
                Text(
                    option.name,
                    softWrap = false,
                    fontSize = ROOM_INFO_COMPACT_FONT_SIZE,
                    color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = { onSelect(option) })
                        .semantics { contentDescription = "$label ${option.name}" }
                        .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                        .padding(horizontal = if (compact) 2.dp else 5.dp, vertical = 3.dp),
                )
            }
        }
    }
}

@Composable
internal fun TilePickerField(label: String, value: String, tag: String, enabled: Boolean, onClick: () -> Unit,
    popup: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = LocalEditorTheme.current.fontSize.value.detail,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(tilePropertiesLabelWidth()))
        Box(Modifier.weight(1f)) {
            Surface(Modifier.fillMaxWidth().heightIn(min = 28.dp).testTag(tag).clickable(enabled = enabled, onClick = onClick),
                shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
                Row(Modifier.padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(value, fontSize = LocalEditorTheme.current.fontSize.value.detail, modifier = Modifier.weight(1f),
                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
                    if (enabled) Text("▾", fontSize = LocalEditorTheme.current.fontSize.value.detail)
                }
            }
            popup()
        }
    }
}
