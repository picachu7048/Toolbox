package com.example.asciibinaryapp

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
}
