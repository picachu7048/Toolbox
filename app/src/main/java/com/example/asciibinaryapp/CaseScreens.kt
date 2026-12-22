package com.example.asciibinaryapp

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Options(items: List<String>, selected: String, select: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach {
            FilterChip(selected == it, { select(it) }, label = { Text(it) })
        }
    }
}

@Composable
internal fun Register(items: List<Incident>, busy: Boolean, edit: (Incident) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    val visible = remember(items, query, filter) {
        items.filter {
            (filter == "All" || it.status == filter) &&
                (it.title.contains(query, true) || it.notes.contains(query, true) ||
                    it.verdict.contains(query, true) || it.source.contains(query, true) ||
                    it.severity.contains(query, true) || it.id.toString() == query.removePrefix("#"))
        }
    }
    var exporting by remember { mutableStateOf(false) }
    var exportMessage by remember { mutableStateOf<String?>(null) }
    fun write(uri: Uri?, pdf: Boolean) {
        if (uri == null) return
        exportMessage = null
        exporting = true
        val snapshot = visible
        val format = if (pdf) "PDF" else "CSV"
        scope.launch {
            val message = try {
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                        if (pdf) CaseReports.pdf(snapshot, it) else CaseReports.csv(snapshot, it)
                    }
                }
                "$format saved · " + snapshot.size + if (snapshot.size == 1) " case" else " cases"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "Export failed. Check the destination and retry."
            } finally {
                exporting = false
            }
            exportMessage = message
        }
    }
    val pdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) {
        write(it, true)
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        write(it, false)
    }

    Button(onClick = { edit(Incident()) }, enabled = !busy && !exporting,
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("New incident") }
    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (items.isEmpty()) {
        Panel {
            Text("No saved cases", style = MaterialTheme.typography.titleMedium)
            Hint("Start with a log analysis or enter a case manually. Raw inputs are never saved automatically.")
        }
    } else {
        OutlinedTextField(query, { query = it.take(120) }, Modifier.fillMaxWidth(),
            singleLine = true, label = { Text("Search cases") })
        Options(listOf("All", "Open", "Closed"), filter) { filter = it }
        Panel {
            Text("Export " + visible.size + " cases", style = MaterialTheme.typography.titleMedium)
            Hint("Reports include the displayed cases and notes in plain text. Choose a private location.")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val ready = visible.isNotEmpty() && !exporting
                OutlinedButton({ pdf.launch("Toolbox-cases.pdf") }, enabled = ready) { Text("Save PDF") }
                OutlinedButton({ csv.launch("Toolbox-cases.csv") }, enabled = ready) { Text("Save CSV") }
            }
            if (exporting) LinearProgressIndicator(Modifier.fillMaxWidth())
            exportMessage?.let { message ->
                Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (visible.isEmpty()) Hint("No matches. Change the search or filter.")
        visible.forEach { item ->
            Surface(onClick = { edit(item) }, enabled = !busy && !exporting,
                shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("#" + item.id + "   /   " + item.severity + "   /   " + item.status,
                        color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    Text(item.title, fontWeight = FontWeight.SemiBold)
                    Hint(item.verdict + " · " + item.source)
                    Hint(item.date)
                }
            }
        }
    }
}

@Composable
internal fun CaseEditor(
    original: Incident, busy: Boolean, onCancel: () -> Unit,
    onSave: (Incident) -> Unit, onDelete: () -> Unit
) {
    var draft by remember(original) { mutableStateOf(original) }
    var confirm by remember { mutableStateOf<String?>(null) }
    fun cancel() {
        if (draft == original) onCancel() else confirm = "Discard edits"
    }
    BackHandler { if (!busy) cancel() }
    Heading(if (draft.id == 0L) "New incident" else "Case #" + draft.id)
    Hint(draft.source + " · " + draft.date)
    OutlinedTextField(draft.title, { draft = draft.copy(title = it.take(100)) },
        Modifier.fillMaxWidth().testTag("caseTitle"), label = { Text("Case title") }, singleLine = true)
    Panel {
        Text("Severity", fontWeight = FontWeight.SemiBold)
        Options(severities, draft.severity) { draft = draft.copy(severity = it) }
        Text("Classification", fontWeight = FontWeight.SemiBold)
        Options(verdicts, draft.verdict) { draft = draft.copy(verdict = it) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Mark closed", Modifier.weight(1f))
            Switch(draft.closed, { draft = draft.copy(closed = it) }, Modifier.testTag("caseClosed"))
        }
    }
    OutlinedTextField(draft.notes, { draft = draft.copy(notes = it.take(2000)) },
        Modifier.fillMaxWidth().testTag("caseNotes"), minLines = 4, maxLines = 8,
        label = { Text("Evidence summary and actions") },
        supportingText = { Text("Keep secrets out of notes. " + draft.notes.length + " / 2000") })
    Button(onClick = { onSave(draft) }, enabled = !busy && draft.title.isNotBlank(),
        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)) { Text("Save incident") }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton({ cancel() }, enabled = !busy) { Text("Cancel") }
        if (draft.id != 0L) {
            TextButton({ confirm = "Delete case" }, enabled = !busy) {
                Text("Delete case", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    confirm?.let { action ->
        AlertDialog(onDismissRequest = { confirm = null },
            title = { Text("$action?") },
            text = { Text("This action cannot be undone.") },
            confirmButton = {
                TextButton({
                    confirm = null
                    if (action == "Delete case") onDelete() else onCancel()
                }) { Text("Confirm") }
            },
            dismissButton = { TextButton({ confirm = null }) { Text("Keep editing") } })
    }
}
