package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.posColors

@Composable
fun PosCard(
    modifier: Modifier = Modifier,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentPadding: PaddingValues = PaddingValues(14.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun PosSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            letterSpacing = 0.8.sp
        )
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun PosTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    textAlign: TextAlign = TextAlign.Start,
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge,
    singleLine: Boolean = true,
    compact: Boolean = false
) {
    val shape = RoundedCornerShape(8.dp)

    var textFieldValueState by remember {
        mutableStateOf(
            TextFieldValue(
                text = value,
                selection = TextRange(value.length)
            )
        )
    }
    var lastExternalValue by remember { mutableStateOf(value) }
    val pendingSentValues = remember { ArrayDeque<String>() }

    if (value != lastExternalValue) {
        lastExternalValue = value
        val matchIdx = pendingSentValues.indexOf(value)
        if (matchIdx >= 0) {
            repeat(matchIdx + 1) { pendingSentValues.removeFirst() }
        } else if (value != textFieldValueState.text) {
            pendingSentValues.clear()
            textFieldValueState = TextFieldValue(
                text = value,
                selection = TextRange(value.length)
            )
        }
    }

    Box(
        modifier = modifier
            .heightIn(min = if (compact) 36.dp else 44.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(
                horizontal = if (compact) 8.dp else 10.dp,
                vertical = if (compact) 6.dp else 10.dp
            ),
        contentAlignment = when (textAlign) {
            TextAlign.Center -> Alignment.Center
            TextAlign.End -> Alignment.CenterEnd
            else -> Alignment.CenterStart
        }
    ) {
        if (textFieldValueState.text.isEmpty()) {
            Text(
                text = placeholder,
                style = textStyle.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                textAlign = textAlign,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth()
            )
        }
        BasicTextField(
            value = textFieldValueState,
            onValueChange = { incoming ->
                val sanitized = when (keyboardType) {
                    KeyboardType.Number -> sanitizeIntegerWithCursor(incoming)
                    KeyboardType.Decimal -> sanitizeDecimalWithCursor(incoming)
                    else -> incoming
                }
                val textChanged = sanitized.text != textFieldValueState.text
                textFieldValueState = sanitized
                if (textChanged) {
                    if (pendingSentValues.size >= 30) {
                        pendingSentValues.removeFirst()
                    }
                    pendingSentValues.addLast(sanitized.text)
                    onValueChange(sanitized.text)
                }
            },
            singleLine = singleLine,
            textStyle = textStyle.copy(
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = textAlign
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

private fun sanitizeIntegerWithCursor(incoming: TextFieldValue): TextFieldValue {
    val text = incoming.text
    val filtered = text.filter { it.isDigit() }
    if (filtered == text) return incoming
    val cursor = incoming.selection.start.coerceIn(0, text.length)
    val newCursor = text.substring(0, cursor).count { it.isDigit() }
    return TextFieldValue(
        text = filtered,
        selection = TextRange(newCursor.coerceIn(0, filtered.length))
    )
}

private fun sanitizeDecimalWithCursor(incoming: TextFieldValue): TextFieldValue {
    val raw = incoming.text
    val cursor = incoming.selection.start.coerceIn(0, raw.length)
    val sb = StringBuilder()
    var hasDot = false
    var newCursor = 0
    for (i in raw.indices) {
        val ch = if (raw[i] == ',') '.' else raw[i]
        val keep = if (ch.isDigit()) {
            true
        } else if (ch == '.' && !hasDot) {
            hasDot = true
            true
        } else {
            false
        }
        if (keep) {
            sb.append(ch)
            if (i < cursor) newCursor++
        }
    }
    val result = sb.toString()
    if (result == raw) return incoming
    return TextFieldValue(
        text = result,
        selection = TextRange(newCursor.coerceIn(0, result.length))
    )
}

@Composable
fun PosPrimaryButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        content = content
    )
}

@Composable
fun PosSubtleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = Color.Transparent,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable RowScope.() -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        content = content
    )
}

@Composable
fun PosWhatsAppButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        shape = MaterialTheme.shapes.small,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.posColors.whatsapp,
            contentColor = Color.White
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        content = content
    )
}

fun monoNumericStyle(
    fontSizeSp: Int = 15,
    fontWeight: FontWeight = FontWeight.Bold
): TextStyle = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = fontWeight,
    fontSize = fontSizeSp.sp,
    fontFeatureSettings = "tnum"
)

/**
 * Formats alphanumeric codes into hyphen-separated groups (e.g. XXXX-XXXX or XXXX-XXXX-XXXX)
 * without mutating state or shifting cursor offsets.
 */
class DashedCodeVisualTransformation(private val groupSize: Int = 4) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val formatted = buildString {
            raw.forEachIndexed { index, ch ->
                if (index > 0 && index % groupSize == 0) append('-')
                append(ch)
            }
        }

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                val dashesBefore = if (clamped == 0) 0 else (clamped - 1) / groupSize
                return (clamped + dashesBefore).coerceIn(0, formatted.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                val dashesBefore = clamped / (groupSize + 1)
                return (clamped - dashesBefore).coerceIn(0, raw.length)
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}
