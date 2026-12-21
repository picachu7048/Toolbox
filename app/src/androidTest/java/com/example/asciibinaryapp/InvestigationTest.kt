package com.example.asciibinaryapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import android.app.Activity
import android.app.Instrumentation
import android.content.ContentValues
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.provider.MediaStore
import android.view.WindowManager
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class InvestigationTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    private fun tap(label: String) {
        screen.onNodeWithText(label).performScrollTo().performClick()
    }

    private fun awaitText(label: String) {
        screen.waitUntil(timeoutMillis = 15000) {
            screen.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test fun sampleToCaseAndBack() {
        tap("Try example")
        tap("Analyze log")
        awaitText("High priority")
        tap("Create incident")
        screen.onNodeWithTag("caseTitle").performTextReplacement("Lab review 7048")
        tap("True positive")
        tap("Save incident")
        awaitText("Incident register")
        awaitText("Lab review 7048")
        screen.onNodeWithText("True positive · Log analysis").assertExists()
        tap("Lab review 7048")
        screen.onNodeWithTag("caseClosed").performScrollTo().performClick()
        tap("Save incident")
        awaitText("Incident register")
        tap("Closed")
        screen.onNodeWithText("Lab review 7048").assertExists()
        tap("Lab review 7048")
        tap("Delete case")
        screen.onNodeWithText("Confirm").performClick()
        awaitText("Incident register")
        screen.onNodeWithText("Lab review 7048").assertDoesNotExist()
    }

    @Test fun urlReviewShowsTheHostAndFlags() {
        screen.onNodeWithText("Tools").performClick()
        tap("URL review")
        screen.onNodeWithTag("url").performTextReplacement("http://example.org/lesson")
        tap("Review URL")
        screen.onNodeWithText("example.org").assertExists()
        screen.onNodeWithText("Unencrypted HTTP", substring = true).assertExists()
    }

    @Test fun generatesHashAndClearsStaleOutput() {
        screen.onNodeWithText("Tools").performClick()
        tap("Hash generator")
        screen.onNodeWithTag("hashText").performTextReplacement("abc")
        tap("Generate hash")
        awaitText("Copy hash")
        screen.onNodeWithTag("digest").assertTextEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        tap("SHA-512")
        screen.onNodeWithTag("digest").assertDoesNotExist()
    }

    @Test fun readsBoundedUtf8InputAndHashesMultiBlockFiles() {
        assertEquals("Demo", readLog("\uFEFFDemo".byteInputStream()))
        assertTrue(runCatching { readLog(ByteArray(MAX_TEXT + 1).inputStream()) }.isFailure)
        assertTrue(runCatching { readLog(byteArrayOf(-1).inputStream()) }.isFailure)
        val data = ByteArray(120000) { (it % 251).toByte() }
        val a = Analysis.digest(data.inputStream(), "SHA-256")
        data[100000] = 0
        assertFalse(Analysis.matches(a, Analysis.digest(data.inputStream(), "SHA-256")))
    }

    @Test fun privateStorageAndReportFormats() {
        val context = screen.activity.applicationContext
        val name = "test-" + System.nanoTime() + ".db"
        try {
            val item = Incident(title = " =SUM(1,2)", notes = "Lab \"entry\"\n" + "Test line\n".repeat(90))
            IncidentStore(context, name).use { it.save(item) }
            IncidentStore(context, name).use { db ->
                val saved = db.list().single()
                assertEquals(item.notes, saved.notes)
                db.save(saved.copy(closed = true, verdict = "False positive"))
                val rows = db.list()
                assertTrue(rows.single().closed)
                val csv = ByteArrayOutputStream()
                CaseReports.csv(rows, csv)
                val text = csv.toString("UTF-8")
                assertTrue(text.contains("\"'=SUM(1,2)\""))
                assertTrue(text.contains("Lab \"\"entry\"\""))
                val pdf = ByteArrayOutputStream()
                CaseReports.pdf(rows, pdf)
                assertTrue(pdf.toString("ISO-8859-1").startsWith("%PDF-"))
                db.remove(saved.id)
                assertTrue(db.list().isEmpty())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun socReportTracesFifteenFailuresAndRedactsTheCase() {
        tap("Investigate logs")
        val record = "10:01:00 action=login status=failed user=demo src_ip=192.0.2.55\n"
        val success = "10:04:00 action=login status=success user=demo src_ip=192.0.2.55"
        screen.onNodeWithTag("logInput").performTextReplacement(record.repeat(15) + success)
        tap("Analyze log")
        awaitText("Suspected successful brute force")
        screen.onNodeWithTag("triage").assertTextEquals("High priority")
        screen.onNodeWithText("93.8%").assertExists()
        screen.onNodeWithText("T1110", substring = true).assertExists()
        screen.onNodeWithTag("keyEvidence").assertTextContains("192.0.2.55", substring = true)
        screen.onNodeWithText("SOC recommendations").assertExists()
        tap("Show event trace")
        tap("Key event")
        screen.onNodeWithText("Line 16 · Success · 15 → 0").assertExists()
        tap("Show raw lines")
        screen.onNodeWithText("Hide raw lines").assertExists()
        tap("Hide event trace")
        tap("Create incident")
        screen.onNodeWithTag("caseTitle").assertTextContains("Suspected successful brute force")
        screen.onNodeWithTag("caseNotes").assertTextContains("T1110", substring = true)
        val notes = screen.onNodeWithTag("caseNotes").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        assertFalse(notes.contains("192.0.2.55") || notes.contains("demo") || notes.contains("10:04:00"))
    }

    @Test fun unsupportedTextIsUnclassifiedAndEditsInvalidateTheReport() {
        tap("Investigate logs")
        screen.onNodeWithTag("logInput").performTextReplacement("backup successful")
        tap("Analyze log")
        awaitText("Unable to classify")
        screen.onNodeWithText("Create incident").assertDoesNotExist()
        tap("Sample")
        screen.onNodeWithTag("triage").assertDoesNotExist()
        tap("Analyze log")
        awaitText("High priority")
        tap("Clear")
        screen.onNodeWithText("Security analysis report").assertDoesNotExist()
        screen.onNodeWithText("Analyze log").assertIsNotEnabled()
    }

    @Test fun indicatorExtractorDeduplicatesAndSanitizesDraft() {
        screen.onNodeWithText("Tools").performClick()
        tap("IOC extractor")
        screen.onNodeWithTag("logInput").performTextReplacement(
            "192.0.2.11 192.0.2.11 https://example.org/?id=private " + "B".repeat(64))
        tap("Extract indicators")
        awaitText("1 IPv4, 1 URLs, 1 hash candidates.")
        screen.onNodeWithText("b".repeat(64)).assertExists()
        screen.onNodeWithText("Security analysis report").assertDoesNotExist()
        tap("Create incident")
        screen.onNodeWithTag("caseNotes").assertTextContains("1 IPv4, 1 URLs, 1 hash candidates.")
    }

    @Test fun passwordFeedbackChangesAndClears() {
        screen.onNodeWithText("Tools").performClick()
        tap("Password strength")
        val sample = screen.onNodeWithTag("sample")
        sample.performTextReplacement("password123")
        screen.onNodeWithText("Weak").assertExists()
        sample.performTextReplacement("fictional violet meadow")
        screen.onNodeWithText("Longer sample").assertExists()
        tap("Clear sample")
        screen.onNodeWithText("No sample").assertExists()
        screen.onNodeWithText("Create incident").assertDoesNotExist()
    }

    @Test fun lockOnStartupProtectsWindowAndShowsAccessGate() {
        val pref = screen.activity.getSharedPreferences("appearance", 0)
        val old = pref.all["app_lock"] as? Boolean
        try {
            pref.edit().putBoolean("app_lock", true).commit()
            screen.activityRule.scenario.recreate()
            awaitText("Toolbox is locked")
            screen.onNodeWithText("Unlock").assertExists()
            screen.runOnIdle {
                assertTrue(screen.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            }
        } finally {
            val change = pref.edit()
            if (old == null) change.remove("app_lock") else change.putBoolean("app_lock", old)
            change.commit()
        }
    }

    // Intercept only the system chooser. All reads/writes use a real content URI.
    @androidx.annotation.RequiresApi(29)
    private fun document(action: String, button: String, data: String?, check: (Uri) -> Unit) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val resolver = screen.activity.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "toolbox-test-" + System.nanoTime() + ".txt")
            put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
        }
        val uri = checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        try {
            if (data != null) checkNotNull(resolver.openOutputStream(uri)).use { it.write(data.toByteArray()) }
            val filter = IntentFilter(action).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                addDataType("*/*")
            }
            val reply = Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(uri))
            val monitor = instrumentation.addMonitor(filter, reply, true)
            try {
                tap(button)
                screen.waitUntil(timeoutMillis = 10000) { monitor.hits > 0 }
                check(uri)
            } finally {
                instrumentation.removeMonitor(monitor)
            }
        } finally {
            resolver.delete(uri, null, null)
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    fun filePickerResultMatchesAndRejectsBadReferences() {
        screen.onNodeWithText("Tools").performClick()
        tap("File integrity")
        val expected = screen.onNode(hasSetTextAction())
        expected.performTextReplacement("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        document(Intent.ACTION_OPEN_DOCUMENT, "Select file", "abc") {
            awaitText("Digests match")
            expected.performTextReplacement("bad")
            awaitText("Expected digest must contain 64 hex digits.")
            expected.performTextReplacement("0".repeat(64))
            awaitText("Digest mismatch")
            tap("Create incident")
            screen.onNodeWithTag("caseNotes").assertTextContains("Digest mismatch", substring = true)
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    fun importTrainingLogViaContentResolver() {
        tap("Investigate logs")
        document(Intent.ACTION_OPEN_DOCUMENT, "Import file", Analysis.example) {
            screen.waitUntil(timeoutMillis = 10000) {
                screen.onAllNodes(hasTestTag("logInput") and hasText("09:07", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            tap("Analyze log")
            awaitText("High priority")
        }
    }

    @Test @SdkSuppress(minSdkVersion = 29)
    fun searchFiltersExportsAndDashboardRefreshes() {
        val resolver = screen.activity.contentResolver
        val name = "Fixture-" + System.nanoTime()
        screen.onNodeWithText("Cases").performClick()
        tap("New incident")
        screen.onNodeWithTag("caseTitle").performTextReplacement(name)
        tap("High")
        tap("Save incident")
        awaitText(name)
        screen.onNodeWithText("Home").performClick()
        awaitText("High risk")
        tap("View cases")
        awaitText(name)
        screen.onNode(hasSetTextAction()).performTextReplacement(name)
        tap("Closed")
        screen.onNodeWithText("Save PDF").assertIsNotEnabled()
        tap("Open")
        awaitText("Export 1 cases")
        fun exported(uri: Uri): String = checkNotNull(resolver.openInputStream(uri)).use {
            it.readBytes().toString(Charsets.ISO_8859_1)
        }
        document(Intent.ACTION_CREATE_DOCUMENT, "Save CSV", null) { uri ->
            awaitText("CSV saved · 1 case")
            assertTrue(exported(uri).contains(name))
        }
        screen.waitForIdle()
        document(Intent.ACTION_CREATE_DOCUMENT, "Save PDF", null) { uri ->
            awaitText("PDF saved · 1 case")
            assertTrue(exported(uri).contains("%%EOF"))
            assertTrue(exported(uri).startsWith("%PDF-"))
        }
        // Both the search box and the row contain the query. Target the saved case.
        screen.onNode(hasText(name) and hasText("Pending · Manual"))
            .performScrollTo().performClick()
        tap("Delete case")
        screen.onNodeWithText("Confirm").performClick()
        awaitText("Incident register")
    }
}
