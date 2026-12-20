package com.example.asciibinaryapp

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// The paths share a 24-unit grid. Only the theme button needs a standalone spoken label.
internal enum class Glyph(val data: String) {
    Home("M3 10L12 3L21 10V20H14V14H10V20H3Z"),
    Tools("M4 4H10V10H4Z M14 4H20V10H14Z M4 14H10V20H4Z M14 14H20V20H14Z"),
    Cases("M3 6Q3 4 5 4H10L13 7H19Q21 7 21 9V18Q21 20 19 20H5Q3 20 3 18Z M3 10H21"),
    Shield("M12 3L20 6V11Q20 18 12 21Q4 18 4 11V6Z M8 12L11 15L16 9"),
    File("M5 3H14L19 8V21H5Z M14 3V8H19 M9 12H15 M9 16H13"),
    Link("M10 14A5 5 0 0 0 17 14L20 11A5 5 0 0 0 13 4L11 6 M14 10A5 5 0 0 0 7 10L4 13A5 5 0 0 0 11 20L13 18"),
    Search("M17 10A7 7 0 1 1 3 10A7 7 0 0 1 17 10 M15 15L21 21"),
    Hash("M9 3L6 21 M18 3L15 21 M4 9H21 M3 15H20"),
    Lock("M5 10H19V21H5Z M8 10V7A4 4 0 0 1 16 7V10 M12 14V17"),
    Moon("M21 13 A9 9 0 1 1 11 3 A7 7 0 0 0 21 13 Z"),
    Sun("M16 12 A4 4 0 1 1 8 12 A4 4 0 1 1 16 12 Z M12 2V4 M12 20V22 M2 12H4 M20 12H22 M5 5L6.5 6.5 M17.5 17.5L19 19 M5 19L6.5 17.5 M17.5 6.5L19 5"),
    Forward("M4 12H20 M14 6L20 12L14 18"),
    Back("M20 12H4 M10 6L4 12L10 18"),
    Convert("M3 7H21 L17 3 M21 17H3 L7 21"),
    Paste("M8 5H6 Q4 5 4 7V19 Q4 21 6 21H18 Q20 21 20 19V7 Q20 5 18 5H16 M9 3H15V7H9Z M9 12H15 M9 16H13"),
    Copy("M10 8H19 Q21 8 21 10V19 Q21 21 19 21H10 Q8 21 8 19V10 Q8 8 10 8Z M15 5V4 Q15 3 14 3H5 Q3 3 3 5V14 Q3 15 5 15H5"),
    Clear("M6 6L18 18 M18 6L6 18"),
    History("M3 5V10H8 M3 10A9 9 0 1 1 5 18 M12 7V12L15 14")
}

@Composable
internal fun Mark(icon: Glyph, color: Color = LocalContentColor.current) {
    val path = remember(icon) { PathParser().parsePathString(icon.data).toPath() }
    Canvas(Modifier.size(20.dp)) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
internal fun BrandBar(dark: Boolean, onToggle: () -> Unit, subtitle: String = "Text converter") {
    val palette = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.ic_toolbox), null, Modifier.size(46.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold,
                fontSize = 24.sp, letterSpacing = (-0.7).sp)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = palette.onSurfaceVariant)
        }
        val label = if (dark) "Switch to light mode" else "Switch to dark mode"
        IconButton(
            onClick = onToggle,
            modifier = Modifier.testTag("theme").semantics { contentDescription = label },
            colors = IconButtonDefaults.iconButtonColors(containerColor = palette.surface)
        ) {
            Crossfade(dark, animationSpec = tween(160), label = "Theme") {
                Mark(if (it) Glyph.Sun else Glyph.Moon)
            }
        }
    }
}

@Composable
internal fun Direction(reverse: Boolean, onSelect: (Boolean) -> Unit) {
    val palette = MaterialTheme.colorScheme
    val slide = animateFloatAsState(if (reverse) 1f else 0f, tween(220), label = "Direction")
    Row(
        Modifier.fillMaxWidth().selectableGroup()
            .background(palette.surfaceVariant, RoundedCornerShape(18.dp))
            .padding(4.dp)
            .drawBehind {
                val half = size.width / 2
                val position = if (layoutDirection == LayoutDirection.Rtl) 1f - slide.value else slide.value
                drawRoundRect(palette.surface, Offset(half * position, 0f), Size(half, size.height),
                    CornerRadius(14.dp.toPx()))
            }
    ) {
        listOf(false, true).forEach { decode ->
            val selected = decode == reverse
            val tint by animateColorAsState(
                if (selected) palette.primary else palette.onSurfaceVariant, tween(150), label = "Tab"
            )
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .selectable(selected, role = Role.RadioButton) { onSelect(decode) }
                    .heightIn(min = 48.dp).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Mark(if (decode) Glyph.Back else Glyph.Forward, tint)
                Spacer(Modifier.width(8.dp))
                Text(if (decode) "Decode" else "Encode", color = tint, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Formats(mode: Mode, onSelect: (Mode) -> Unit) {
    val palette = MaterialTheme.colorScheme
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Format", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(if (mode == Mode.ASCII) "7-bit ASCII" else "UTF-8",
                color = palette.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(4.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (item in Mode.entries) {
                val active = mode == item
                val bg by animateColorAsState(if (active) palette.primary else palette.surface,
                    tween(140), label = "Format background")
                val fg by animateColorAsState(if (active) palette.onPrimary else palette.onSurfaceVariant,
                    tween(140), label = "Format text")
                Box(Modifier.clip(RoundedCornerShape(14.dp))
                    .selectable(active, role = Role.RadioButton) { onSelect(item) }
                    .padding(vertical = 5.dp)
                    .background(bg, RoundedCornerShape(12.dp))
                    .sizeIn(minWidth = 48.dp, minHeight = 38.dp)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(item.label, color = fg, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun InputCard(
    value: String, title: String, placeholder: String, problem: String?,
    onEdit: (String) -> Unit, onPaste: () -> Unit
) {
    val palette = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, if (problem == null) palette.outlineVariant else palette.error)
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val empty = value.isEmpty()
                TextButton(onClick = { if (empty) onPaste() else onEdit("") }) {
                    Mark(if (empty) Glyph.Paste else Glyph.Clear)
                    Spacer(Modifier.width(6.dp))
                    Text(if (empty) "Paste" else "Clear")
                }
            }
            BasicTextField(
                value = value,
                onValueChange = onEdit,
                modifier = Modifier.fillMaxWidth().testTag("input").semantics {
                    contentDescription = title
                    problem?.let { error(it) }
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = palette.onSurface, fontFamily = FontFamily.Monospace, letterSpacing = 0.sp
                ),
                cursorBrush = SolidColor(palette.primary),
                minLines = 3, maxLines = 6,
                decorationBox = { field ->
                    Box {
                        if (value.isEmpty()) Text(placeholder, color = palette.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium)
                        field()
                    }
                }
            )
            Spacer(Modifier.height(10.dp))
            if (problem != null) {
                Text(problem, Modifier.testTag("feedback").semantics { liveRegion = LiveRegionMode.Polite },
                    color = palette.error, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
internal fun ExampleCard(mode: Mode, reverse: Boolean, onTry: (String) -> Unit) {
    val sample = when {
        reverse -> mode.example
        mode == Mode.ASCII -> "S"
        else -> "Hi"
    }
    val output = remember(mode, reverse) { TextConverter.convert(sample, mode, reverse) }
    val palette = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(20.dp), color = palette.primaryContainer,
        contentColor = palette.onPrimaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Example", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { onTry(sample) }) { Text("Try example") }
            }
            Text("$sample  →  $output", fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
internal fun ResultCard(value: String, onCopy: () -> Unit, onReuse: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(20.dp), color = palette.primaryContainer,
        contentColor = palette.onPrimaryContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Result", Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onCopy) {
                    Mark(Glyph.Copy)
                    Spacer(Modifier.width(6.dp))
                    Text("Copy")
                }
            }
            SelectionContainer {
                Text(value, Modifier.fillMaxWidth().testTag("result"),
                    fontFamily = FontFamily.Monospace, letterSpacing = 0.sp)
            }
            if (value.isBlank()) Text("This result contains only whitespace.")
            TextButton(onClick = onReuse, modifier = Modifier.align(Alignment.End)) {
                Mark(Glyph.Convert)
                Spacer(Modifier.width(8.dp))
                Text("Use as input")
            }
        }
    }
}
