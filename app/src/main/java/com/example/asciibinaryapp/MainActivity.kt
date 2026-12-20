package com.example.asciibinaryapp

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.PersistableBundle
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.asciibinaryapp.ui.theme.ToolboxTheme

class MainActivity : FragmentActivity() {
    private lateinit var gate: AppLock

    override fun onStop() {
        gate.lock()
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gate = AppLock(this)
        val preferences = getSharedPreferences("appearance", MODE_PRIVATE)
        setContent {
            val systemDark = isSystemInDarkTheme()
            var dark by rememberSaveable { mutableStateOf(preferences.getBoolean("dark", systemDark)) }
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0x66101D32)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            ToolboxTheme(darkTheme = dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Workbench(gate, dark) {
                        dark = !dark
                        preferences.edit().putBoolean("dark", dark).apply()
                    }
                    LockScreen(gate) { finish() }
                }
            }
        }
    }
}

@Composable
internal fun ToolboxScreen(dark: Boolean, onToggle: () -> Unit) {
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

    fun edit(value: String) {
        input = value
        resetResult()
    }

    fun convert() {
        focus.clearFocus()
        try {
            result = TextConverter.convert(input, mode, reverse)
            problem = null
            val direction = if (reverse) "Decode" else "Encode"
            history.add(0, direction + " · " + mode.label)
            if (history.size > 3) history.removeAt(history.lastIndex)
        } catch (e: IllegalArgumentException) {
            result = null
            problem = e.message ?: "Check your input."
        }
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 580.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            BrandBar(dark, onToggle)
            Direction(reverse) {
                if (reverse != it) {
                    reverse = it
                    resetResult()
                }
            }
            Formats(mode) {
                if (mode != it) {
                    mode = it
                    resetResult()
                }
            }
            InputCard(
                value = input,
                title = if (reverse) mode.label + " input" else "Plain text",
                placeholder = if (reverse) mode.example else "Type or paste text here",
                problem = problem,
                onEdit = ::edit,
                onPaste = {
                    val text = clipboardText(context)
                    if (!text.isNullOrEmpty()) edit(text)
                    else Toast.makeText(context, "No text to paste", Toast.LENGTH_SHORT).show()
                }
            )
            Button(
                onClick = ::convert,
                shape = RoundedCornerShape(17.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
            ) {
                Mark(Glyph.Convert)
                Spacer(Modifier.width(10.dp))
                Text("Convert", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            if (input.isEmpty()) ExampleCard(mode, reverse, ::edit)
            AnimatedVisibility(
                visible = result != null,
                enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { minOf(it, 144) / 6 },
                exit = ExitTransition.None
            ) {
                result?.let { value ->
                    ResultCard(
                        value,
                        onCopy = { copyResult(context, value) },
                        onReuse = {
                            reverse = !reverse
                            edit(value)
                        }
                    )
                }
            }
            if (history.isNotEmpty()) RecentConversions(history) { history.clear() }
        }
    }
}

@Composable
private fun RecentConversions(history: List<String>, onClear: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent conversions", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClear) { Text("Clear history") }
        }
        history.forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
                Mark(Glyph.History, MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(10.dp))
                Text(entry, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// User-initiated only. Never resolve a URI or launch an intent from a clip.
private fun clipboardText(context: Context): String? {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val clip = clipboard.primaryClip ?: return null
    return if (clip.itemCount > 0) clip.getItemAt(0).text?.toString() else null
}

internal fun copyResult(context: Context, value: String) {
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
