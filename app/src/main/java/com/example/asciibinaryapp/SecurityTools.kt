package com.example.asciibinaryapp

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.nio.charset.CharacterCodingException

@Composable
internal fun ToolScreen(tool: Tool, demo: Boolean, onCase: (Incident) -> Unit) {
    when (tool) {
        Tool.LOG, Tool.IOC -> InspectScreen(tool, demo, onCase)
        Tool.URL -> UrlScreen(onCase)
        Tool.HASH, Tool.FILE -> DigestScreen(tool == Tool.FILE, onCase)
        Tool.PASSWORD -> PasswordScreen()
    }
}

private fun stream(context: Context, uri: Uri): InputStream {
    require(uri.scheme == "content") { "Select a document from the Android file picker." }
    return checkNotNull(context.contentResolver.openInputStream(uri))
}

// Never trust a provider's length metadata. Reject oversized logs instead of silently truncating.
internal fun readLog(input: InputStream): String {
    val buffer = ByteArray(MAX_TEXT + 1)
    var size = 0
    while (size < buffer.size) {
        val count = input.read(buffer, size, buffer.size - size)
        if (count < 0) break
        require(count > 0) { "File provider stopped reading. Choose another copy." }
        size += count
    }
    require(size <= MAX_TEXT) { "Choose a UTF-8 log of at most 64 KiB." }
    return buffer.decodeToString(0, size, throwOnInvalidSequence = true).removePrefix("\uFEFF")
}

@Composable
private fun RunButton(label: String, ready: Boolean, action: () -> Unit) {
    Button(action, enabled = ready, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text(label) }
}

@Composable
private fun FindingList(label: String, values: Set<String>) {
    if (values.isEmpty()) return
    Panel {
        Text(label + " · " + values.size, style = MaterialTheme.typography.titleMedium)
        SelectionContainer {
            Text(values.take(40).joinToString("\n"), fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall)
        }
        if (values.size > 40) Hint("First 40 displayed. Narrow the input for more detail.")
    }
}

@Composable
private fun InspectScreen(tool: Tool, demo: Boolean, onCase: (Incident) -> Unit) {
    val isLog = tool == Tool.LOG
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var raw by remember { mutableStateOf(if (demo) Analysis.example else "") }
    var result by remember { mutableStateOf<Findings?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    fun change(text: String) {
        result = null
        if (text.length > MAX_TEXT) {
            error = "Paste up to 65,536 characters. The previous text was kept."
        } else {
            raw = text
            error = null
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            working = true
            result = null
            scope.launch {
                try {
                    change(withContext(Dispatchers.IO) { stream(context, uri).use(::readLog) })
                } catch (_: CharacterCodingException) {
                    error = "Choose a plain UTF-8 text file."
                } catch (e: IllegalArgumentException) {
                    error = e.message
                } catch (_: Exception) {
                    error = "Could not read this file. Select a local text document."
                } finally { working = false }
            }
        }
    }
    Hint(if (isLog) "Use one record per line. Firewall correlation uses timestamps. Paste other login records oldest first."
        else "Extract candidates from text. An indicator alone does not prove malicious activity.")
    OutlinedTextField(raw, ::change, Modifier.fillMaxWidth().testTag("logInput"),
        enabled = !working, minLines = 4, maxLines = 8, label = { Text("Log or text") })
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ picker.launch(arrayOf("*/*")) }, enabled = !working) { Text("Import file") }
        TextButton({ change(Analysis.example) }, enabled = !working) { Text("Sample") }
        TextButton({ change("") }, enabled = !working) { Text("Clear") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    RunButton(if (isLog) "Analyze log" else "Extract indicators", !working && raw.isNotBlank()) {
        working = true
        error = null
        val input = raw
        scope.launch {
            try {
                result = withContext(Dispatchers.Default) { Analysis.inspect(input) }
            } catch (_: Exception) {
                error = "Unable to analyze this input."
            } finally { working = false }
        }
    }
    if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
    result?.let { f ->
        val counts = f.addresses.size.toString() + " IPv4, " + f.links.size + " URLs, " + f.hashes.size + " hash candidates."
        if (isLog) {
            SecurityReport(f, raw) {
                onCase(Incident(title = f.alert, source = tool.title, notes = f.summary, severity = f.severity))
            }
            FindingList("Success after failures", f.followedBySuccess)
            FindingList("Repeated failures", f.repeated)
        } else Panel {
            Text("Extracted indicators", Modifier.testTag("triage"), fontWeight = FontWeight.Bold)
            Text(counts)
            OutlinedButton({
                onCase(Incident(title = "Indicator review", source = tool.title, notes = counts))
            }) { Text("Create incident") }
        }
        FindingList("IPv4 addresses", f.addresses)
        FindingList("URLs", f.links)
        FindingList("Hash candidates", f.hashes)
    }
}

@Composable
private fun SecurityReport(f: Findings, raw: String, create: () -> Unit) {
    val palette = MaterialTheme.colorScheme
    val tone = when (f.severity) {
        "Critical", "High" -> palette.errorContainer to palette.onErrorContainer
        "Medium" -> palette.tertiaryContainer to palette.onTertiaryContainer
        else -> palette.surfaceVariant to palette.onSurfaceVariant
    }
    Text("Security analysis report", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
        color = tone.first, contentColor = tone.second) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (f.severity == "Unknown") "Unable to classify" else f.severity + " priority",
                Modifier.testTag("triage"), style = MaterialTheme.typography.labelLarge)
            Text(f.alert, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(f.explanation)
            f.mapping?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
        }
    }
    Panel {
        Text(f.coverage, Modifier.testTag("coverage"), fontWeight = FontWeight.Bold)
        if (f.matched < f.lines) {
            Text("${f.lines - f.matched} unclassified. Review those rows in the source file.",
                color = if (f.insufficient) palette.error else palette.onSurfaceVariant)
        }
        if (f.soc.missingTimes > 0) {
            Hint("${f.soc.missingTimes} firewall rows lack a valid timestamp with time zone. Time-based linking is unavailable for those rows.")
        }
        f.transfer?.let { Text(it, Modifier.testTag("outbound"), fontWeight = FontWeight.SemiBold) }
    }
    if (f.soc.signals.isNotEmpty()) SignalPanel(f.soc, raw)
    if (f.events.isNotEmpty()) Panel {
        Text("Authentication overview", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Failures" to f.failures.toString(), "Successes" to f.successes.toString(),
                "Failure rate" to f.rate).forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        val total = f.failures + f.successes
        if (total > 0) LinearProgressIndicator(progress = { f.failures.toFloat() / total },
            modifier = Modifier.fillMaxWidth(), color = palette.error, trackColor = palette.primaryContainer)
        Text("Longest failure streak  ${f.peak}\nSuccesses after 5+ failures  ${f.escalations.size}")
        if (f.anonymous > 0) Hint("${f.anonymous} events lack both IP and account. Anonymous events are reviewed separately.")
        if (f.events.any { it.reported }) Hint("Includes a reported sequence. The individual events have not been verified.")
    }
    f.primary?.let { focus ->
        Panel {
            Text("Key evidence", style = MaterialTheme.typography.titleMedium)
            SelectionContainer {
                Text("Source IP  ${focus.ip ?: "Unavailable"}\n" +
                    "Destination  ${focus.destination ?: "Unavailable"}\n" +
                    "Target account  ${focus.user ?: "Unavailable"}\n" +
                    "Event time  ${focus.time ?: "Unavailable"}\n" +
                    "Input line  ${focus.line}", Modifier.testTag("keyEvidence"))
            }
            Hint("Firewall events use timestamp order. Other logins use file order. Verify the source and account before attributing activity.")
            EventTrace(f, raw, focus)
        }
    }
    Panel {
        Text("SOC recommendations", style = MaterialTheme.typography.titleMedium)
        f.actions.forEachIndexed { i, step -> Text("${i + 1}. $step") }
        if (f.severity in severities && (f.events.isNotEmpty() || f.soc.signals.isNotEmpty())) {
            Hint("The case starts as Pending. Its summary omits raw lines, identifiers and timestamps.")
            Button(create, modifier = Modifier.fillMaxWidth()) { Text("Create incident") }
        }
    }
}

@Composable
private fun SignalPanel(soc: SocEngine.Result, raw: String) {
    var page by remember(soc) { mutableIntStateOf(0) }
    var reveal by remember(soc) { mutableStateOf(false) }
    val lines = remember(raw) { raw.lines() }
    val pageSize = 6
    val last = soc.signals.lastIndex / pageSize
    Panel {
        Text("Findings · ${soc.signals.size}", style = MaterialTheme.typography.titleMedium)
        Hint("Ordered by priority. Line numbers refer to the original file. Raw evidence can contain sensitive data.")
        if (soc.omitted > 0) Hint("${soc.omitted} additional findings omitted. Analyze a smaller range.")
        TextButton({ reveal = !reveal }) { Text(if (reveal) "Hide evidence" else "Show evidence") }
        soc.signals.drop(page * pageSize).take(pageSize).forEach { signal ->
            HorizontalDivider()
            Text(signal.title, fontWeight = FontWeight.SemiBold)
            Hint(listOf(signal.severity, signal.confidence, signal.mapping).filter { it.isNotBlank() }.joinToString(" · "))
            Text(signal.explanation, style = MaterialTheme.typography.bodyMedium)
            Hint("Evidence lines: " + signal.lines.joinToString(", "))
            if (reveal) {
                SelectionContainer {
                    Text(signal.lines.take(6).joinToString("\n") { n ->
                        "L$n  " + lines[n - 1].take(512)
                    }, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
                Hint("Preview limited to six lines and 512 characters per line.")
            }
        }
        if (last > 0) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton({ page--; reveal = false }, enabled = page > 0) { Text("Earlier findings") }
            TextButton({ page++; reveal = false }, enabled = page < last) { Text("More findings") }
        }
    }
}

@Composable
private fun EventTrace(f: Findings, raw: String, focus: LoginEvent) {
    var expanded by remember(f) { mutableStateOf(false) }
    var page by remember(f) { mutableIntStateOf(0) }
    var reveal by remember(f) { mutableStateOf(false) }
    OutlinedButton({ expanded = !expanded; reveal = false }) {
        Text(if (expanded) "Hide event trace" else "Show event trace")
    }
    if (!expanded) return
    val batch = 6
    val lastPage = f.events.lastIndex / batch
    val lines = remember(raw) { raw.lines() }
    Hint("Counter before and after each login. Raw lines can contain sensitive information.")
    TextButton({ reveal = !reveal }) { Text(if (reveal) "Hide raw lines" else "Show raw lines") }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton({ page = maxOf(0, page - 1); reveal = false }, enabled = page > 0) { Text("Previous") }
        TextButton({ page = minOf(lastPage, page + 1); reveal = false }, enabled = page < lastPage) { Text("Next") }
        TextButton({ page = f.events.indexOf(focus) / batch; reveal = false }) { Text("Key event") }
    }
    Text("Page ${page + 1} of ${lastPage + 1}", style = MaterialTheme.typography.labelLarge)
    val start = page * batch
    f.events.subList(start, minOf(start + batch, f.events.size)).forEach { item ->
        HorizontalDivider()
        val label = if (item.success) "Success" else "Failure"
        Text("Line ${item.line} · $label · ${item.before} → ${item.after}", fontWeight = FontWeight.Bold)
        Hint(listOfNotNull(item.time, item.ip, item.destination, item.user).joinToString(" · ").ifEmpty { "No identifying fields" })
        Text(if (item.reported) "Reported sequence. " + item.reason else item.reason)
        if (reveal) {
            val line = lines[item.line - 1]
            SelectionContainer {
                Text(line.take(512), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
            if (line.length > 512) Hint("Preview limited to 512 characters. Refer to the original file.")
        }
    }
}

@Composable
private fun UrlScreen(onCase: (Incident) -> Unit) {
    var input by remember { mutableStateOf("") }
    var review by remember { mutableStateOf<Review?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    Hint("Offline structural checks only. No browsing, DNS queries or reputation lookup.")
    OutlinedTextField(input, {
        review = null
        if (it.length <= 4096) { input = it; error = null }
        else error = "Maximum 4,096 characters. The previous input was kept."
    }, Modifier.fillMaxWidth().testTag("url"), singleLine = true, label = { Text("HTTP or HTTPS URL") })
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    RunButton("Review URL", input.isNotBlank()) {
        try {
            review = Analysis.review(input)
            error = null
        } catch (e: IllegalArgumentException) { error = e.message }
    }
    review?.let { r ->
        Panel {
            Text("Host", style = MaterialTheme.typography.labelMedium)
            SelectionContainer { Text(r.host, fontWeight = FontWeight.Bold) }
            if (r.flags.isEmpty()) Text("No matching flags. This does not establish safety.")
            r.flags.forEach { Text("• " + it) }
            OutlinedButton({
                onCase(Incident(title = "URL review", source = "URL review",
                    notes = r.flags.joinToString("\n").ifBlank { "No structural flags detected." }))
            }) { Text("Create incident") }
        }
    }
}

@Composable
private fun DigestScreen(file: Boolean, onCase: (Incident) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var algorithm by remember { mutableStateOf("SHA-256") }
    var text by remember { mutableStateOf("") }
    var expected by remember { mutableStateOf("") }
    var digest by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun calculate(uri: Uri?) {
        working = true
        digest = null
        error = null
        val input = text
        val method = algorithm
        scope.launch {
            try {
                digest = withContext(Dispatchers.IO) {
                    val bytes = if (uri == null) input.byteInputStream() else stream(context, uri)
                    bytes.use { Analysis.digest(it, method) }
                }
            } catch (_: Exception) {
                error = "Could not calculate the digest. Try a local file."
            } finally { working = false }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        if (it != null) calculate(it)
    }
    Hint(if (file) "Select a file and compare its digest against a reference from a trusted source."
        else "Hash text as UTF-8, including whitespace. An empty input is valid.")
    if (!working) Options(listOf("SHA-256", "SHA-512"), algorithm) {
        if (it != algorithm) {
            algorithm = it
            digest = null
            expected = ""
            error = null
        }
    }
    if (file) {
        OutlinedTextField(expected, { expected = it }, Modifier.fillMaxWidth(),
            label = { Text("Expected hex digest") }, maxLines = 4)
        RunButton("Select file", !working) { picker.launch(arrayOf("*/*")) }
    } else {
        OutlinedTextField(text, { text = it; digest = null }, Modifier.fillMaxWidth().testTag("hashText"),
            enabled = !working, label = { Text("Text to hash") }, minLines = 3, maxLines = 6)
        RunButton("Generate hash", !working && text.length <= MAX_TEXT) { calculate(null) }
        if (text.length > MAX_TEXT) Hint("Use at most 65,536 characters.")
    }
    if (working) LinearProgressIndicator(Modifier.fillMaxWidth())
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    digest?.let { value ->
        Panel {
            Text(algorithm, style = MaterialTheme.typography.titleMedium)
            SelectionContainer {
                Text(value, Modifier.testTag("digest"), fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodyMedium)
            }
            TextButton({ copyResult(context, value) }) { Text("Copy hash") }
            if (file) {
                if (expected.isBlank()) Hint("Enter a reference digest to compare.")
                else {
                    val match = runCatching { Analysis.matches(value, expected) }
                    val verdict = when (match.getOrNull()) {
                        true -> "Digests match"
                        false -> "Digest mismatch"
                        null -> match.exceptionOrNull()?.message.orEmpty()
                    }
                    Text(verdict, fontWeight = FontWeight.Bold, color =
                        if (match.getOrNull() == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    if (match.isSuccess) OutlinedButton({
                        onCase(Incident(title = "File integrity review", source = "File integrity",
                            severity = if (match.getOrNull() == false) "Medium" else "Low",
                            notes = algorithm + " · " + verdict))
                    }) { Text("Create incident") }
                }
            }
        }
    }
}

@Composable
private fun PasswordScreen() {
    var sample by remember { mutableStateOf("") }
    val strength = Analysis.strength(sample)
    Hint("Only use a fictional example. Never enter a real password. This screen does not save samples.")
    OutlinedTextField(sample, { sample = it.take(256) }, Modifier.fillMaxWidth().testTag("sample"),
        label = { Text("Fictional sample") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = PasswordVisualTransformation())
    Panel {
        Text(strength.label, fontWeight = FontWeight.Bold)
        Text(strength.guidance)
        Hint("Local length and pattern checks only. No breach search or guarantee of safety.")
        TextButton({ sample = "" }) { Text("Clear sample") }
    }
}
