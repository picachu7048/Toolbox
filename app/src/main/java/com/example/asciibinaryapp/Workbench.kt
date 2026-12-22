package com.example.asciibinaryapp

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class Page(val title: String, val icon: Glyph) {
    HOME("Home", Glyph.Home), TOOLS("Tools", Glyph.Tools),
    CASES("Cases", Glyph.Cases), CODEC("Converter", Glyph.Convert)
}

internal enum class Tool(val title: String, val hint: String, val glyph: Glyph) {
    LOG("Log analysis", "Review logins, firewall and web activity", Glyph.File),
    IOC("IOC extractor", "Find IPv4, URLs and hash candidates", Glyph.Search),
    URL("URL review", "Inspect a link without opening it", Glyph.Link),
    HASH("Hash generator", "Calculate SHA-256 or SHA-512", Glyph.Hash),
    FILE("File integrity", "Compare a file with a trusted digest", Glyph.Shield),
    PASSWORD("Password strength", "Check a fictional sample locally", Glyph.Lock)
}

@Composable
internal fun Workbench(lock: AppLock, dark: Boolean, onTheme: () -> Unit) {
    val context = LocalContext.current
    val store = remember { IncidentStore.get(context) }
    val scope = rememberCoroutineScope()
    var page by remember { mutableStateOf(Page.HOME) }
    var tool by remember { mutableStateOf<Tool?>(null) }
    var demo by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<Incident?>(null) }
    var cases by remember { mutableStateOf(emptyList<Incident>()) }
    var busy by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf(false) }

    fun refresh(action: () -> Unit = {}) {
        if (busy) return
        busy = true
        failure = false
        scope.launch {
            try {
                cases = withContext(Dispatchers.IO) {
                    action()
                    store.list()
                }
                if (editor != null) {
                    editor = null
                    page = Page.CASES
                    tool = null
                }
            } catch (_: Exception) {
                failure = true
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) { refresh() }
    fun go(target: Page, selected: Tool? = null, example: Boolean = false) {
        page = target
        tool = selected
        demo = example
    }

    BackHandler(enabled = page != Page.HOME && editor == null) {
        go(if (tool != null) Page.TOOLS else Page.HOME)
    }

    val palette = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val current = editor
            val chosen = tool
            if (page == Page.CODEC && current == null) {
                ToolboxScreen(dark, onTheme)
            } else key(page, chosen, current?.id, demo) {
                Column(
                    Modifier.widthIn(max = 620.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (failure) Text("Could not access case storage. Check free space and retry.", color = palette.error)
                    when {
                        current != null -> CaseEditor(current, busy, onCancel = { editor = null },
                            onSave = { updated -> refresh { store.save(updated) } },
                            onDelete = { refresh { store.remove(current.id) } })
                        chosen != null -> {
                            TextButton(onClick = { go(Page.TOOLS) }) {
                                Mark(Glyph.Back)
                                Spacer(Modifier.width(8.dp))
                                Text("All tools")
                            }
                            Heading(chosen.title)
                            ToolScreen(chosen, demo, onCase = { if (!busy) editor = it })
                        }
                        page == Page.HOME -> {
                            BrandBar(dark, onTheme, "Offline security toolkit · 3.0")
                            Dashboard(cases, lock, open = { go(Page.TOOLS, Tool.LOG, it) },
                                viewCases = { go(Page.CASES) }, tools = { go(Page.TOOLS) })
                        }
                        page == Page.TOOLS -> {
                            Heading("Security tools")
                            Hint("All checks run on this device. Use authorized data only.")
                            Tool.entries.forEach { option ->
                                ToolRow(option) { go(Page.TOOLS, option) }
                            }
                        }
                        else -> {
                            Heading("Incident register")
                            Register(cases, busy) { editor = it }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
        if (editor == null) {
            NavigationBar(containerColor = palette.surface, windowInsets = WindowInsets(0, 0, 0, 0)) {
                Page.entries.forEach { tab ->
                    NavigationBarItem(selected = page == tab, onClick = { go(tab) },
                        icon = { Mark(tab.icon) },
                        label = { Text(tab.title, fontSize = 12.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = palette.primaryContainer, selectedIconColor = palette.primary,
                            selectedTextColor = palette.primary
                        ))
                }
            }
        }
    }
}

@Composable
internal fun Heading(title: String) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
}

@Composable
internal fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
private fun ToolRow(tool: Tool, click: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(onClick = click, shape = RoundedCornerShape(18.dp)) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(42.dp).background(colors.primaryContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center) { Mark(tool.glyph, colors.primary) }
            Column(Modifier.weight(1f)) {
                Text(tool.title, style = MaterialTheme.typography.titleMedium)
                Hint(tool.hint)
            }
            Mark(Glyph.Forward, colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun Dashboard(
    cases: List<Incident>, lock: AppLock, open: (Boolean) -> Unit, viewCases: () -> Unit, tools: () -> Unit
) {
    val mint = Color(0xFF55E8C5)
    val ink = Color(0xFF101D32)
    val colors = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = ink, contentColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Mark(Glyph.Shield, mint)
                Spacer(Modifier.width(8.dp))
                Text("CASE OVERVIEW", color = mint, style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.4.sp)
            }
            Row(Modifier.fillMaxWidth()) {
                val metrics = listOf("Open" to cases.count { !it.closed },
                    "High risk" to cases.count { !it.closed && it.severity in listOf("High", "Critical") },
                    "Closed" to cases.count { it.closed })
                metrics.forEach { (name, value) ->
                    Column(Modifier.weight(1f)) {
                        Text(value.toString(), fontSize = 32.sp, fontWeight = FontWeight.Bold)
                        Text(name, color = Color(0xFFBFCEE3), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Button(onClick = { open(false) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = mint, contentColor = ink)) {
                Text("Investigate logs", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Mark(Glyph.Forward)
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Quick start", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        TextButton(onClick = { open(true) }) { Text("Try example") }
    }
    Surface(onClick = tools, shape = RoundedCornerShape(18.dp), color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.Tools)
            Column(Modifier.weight(1f)) {
                Text("Explore tools", fontWeight = FontWeight.SemiBold)
                Text("Indicators, URLs, hashes and more", style = MaterialTheme.typography.bodySmall)
            }
            Mark(Glyph.Forward)
        }
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Case severity", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = viewCases) { Text("View cases") }
        }
        severities.reversed().forEach { level ->
            val count = cases.count { it.severity == level }
            val portion = count.toFloat() / cases.size.coerceAtLeast(1)
            val fill by animateFloatAsState(portion, tween(260), label = "Severity")
            val hue = when (level) {
                "Critical" -> Color(0xFFD33555)
                "High" -> Color(0xFFE56C62)
                "Medium" -> Color(0xFFDBA33C)
                else -> colors.primary
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(level, Modifier.widthIn(min = 76.dp), style = MaterialTheme.typography.bodyMedium)
                Box(Modifier.weight(1f).height(9.dp).clip(RoundedCornerShape(9.dp)).background(colors.surfaceVariant)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(fill).background(hue))
                }
                Spacer(Modifier.width(14.dp))
                Text(count.toString(), fontWeight = FontWeight.Bold)
            }
        }
        if (cases.isEmpty()) Hint("Save an investigation to populate this chart.")
    }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(Glyph.Lock, colors.primary)
            Spacer(Modifier.width(10.dp))
            Text("App lock", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(checked = lock.enabled, onCheckedChange = { lock.authenticate(true) })
        }
        Hint("Require a biometric or Android screen lock after leaving Toolbox. Exported files stay outside this protection.")
        if (lock.enabled) OutlinedButton(onClick = { lock.lock() }) { Text("Lock now") }
    }
}
