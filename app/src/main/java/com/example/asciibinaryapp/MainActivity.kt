package com.example.asciibinaryapp

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.asciibinaryapp.ui.theme.AsciiBinaryAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val systemDark = isSystemInDarkTheme()
            var dark by rememberSaveable { mutableStateOf(systemDark) }
            AsciiBinaryAppTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize()) {
                    ToolboxScreen(dark) { dark = it }
                }
            }
        }
    }
}

@Composable
private fun ToolboxScreen(dark: Boolean, onDarkChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var mode by rememberSaveable { mutableStateOf(Mode.ASCII) }
    var reverse by rememberSaveable { mutableStateOf(false) }

    // Do not write input, output or conversion history to saved instance state.
    var input by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val history = remember { mutableStateListOf<String>() }

    fun resetResult() {
        result = null
        problem = null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Toolbox", style = MaterialTheme.typography.headlineMedium)
        Setting("Dark Mode", dark, onDarkChange)
        Setting("Reverse Mode", reverse) {
            reverse = it
            resetResult()
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Mode.entries.forEach { item ->
                FilterChip(
                    selected = item == mode,
                    onClick = {
                        if (mode != item) {
                            mode = item
                            resetResult()
                        }
                    },
                    label = { Text(item.label) }
                )
            }
        }
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                resetResult()
            },
            modifier = Modifier.fillMaxWidth().testTag("input"),
            label = { Text(if (reverse) mode.label + " input" else "Text") },
            placeholder = { Text(if (reverse) mode.example else "SOC") },
            supportingText = {
                val hint = when {
                    reverse -> "Example: " + mode.example
                    mode == Mode.ASCII -> "7-bit ASCII characters only"
                    else -> "Text is encoded as UTF-8."
                }
                Text(problem ?: hint, modifier = Modifier.testTag("feedback"))
            },
            isError = problem != null,
            minLines = 3,
            maxLines = 7
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    focus.clearFocus()
                    resetResult()
                    try {
                        result = TextConverter.convert(input, mode, reverse)
                        val direction = if (reverse) "Decode" else "Encode"
                        history.add(0, direction + " · " + mode.label)
                        if (history.size > 3) history.removeAt(history.lastIndex)
                    } catch (e: IllegalArgumentException) {
                        problem = e.message ?: "Check your input."
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text("Convert") }
            TextButton(onClick = {
                input = ""
                resetResult()
            }) { Text("Clear") }
        }

        result?.let { value ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Result", style = MaterialTheme.typography.titleMedium)
                    Text(
                        value,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.testTag("result")
                    )
                    if (value.isBlank()) Text("This result contains only whitespace.")
                    Row {
                        TextButton(onClick = { copyResult(context, value) }) { Text("Copy") }
                        TextButton(onClick = {
                            input = value
                            reverse = !reverse
                            resetResult()
                        }) { Text("Use as input") }
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Recent conversions", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { history.clear() }) { Text("Clear history") }
            }
            history.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

@Composable
private fun Setting(label: String, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(
            value = enabled, role = Role.Switch, onValueChange = onChange
        ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = enabled, onCheckedChange = null)
    }
}

private fun copyResult(context: Context, value: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = ClipData.newPlainText("Toolbox result", value)
    if (Build.VERSION.SDK_INT >= 33) {
        clip.description.extras = PersistableBundle().apply {
            putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
        }
    }
    clipboard.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < 33) {
        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
    }
}
