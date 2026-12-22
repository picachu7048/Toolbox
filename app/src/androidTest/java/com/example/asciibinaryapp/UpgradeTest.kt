package com.example.asciibinaryapp

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class UpgradeTest {
    @get:Rule val screen = createAndroidComposeRule<MainActivity>()

    @Test fun versionOneDatabaseRetainsClosedCasesAndAcceptsCritical() {
        val context = screen.activity.applicationContext
        val name = "upgrade-" + System.nanoTime() + ".db"
        try {
            context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                db.execSQL("CREATE TABLE incidents (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, " +
                    "source TEXT NOT NULL, severity TEXT NOT NULL CHECK(severity IN ('Low','Medium','High')), " +
                    "verdict TEXT NOT NULL, closed INTEGER NOT NULL, notes TEXT NOT NULL, created INTEGER NOT NULL)")
                db.execSQL("INSERT INTO incidents VALUES(42,'Lab','Manual','High','False positive',1,'Legacy note',751)")
                db.version = 1
            }
            IncidentStore(context, name).use { db ->
                val prior = db.list().single()
                assertEquals(Incident(42L, "Lab", "Manual", "High", "False positive", true, "Legacy note", 751L), prior)
                db.save(Incident(title = "Review", severity = "Critical"))
                assertEquals(listOf("Critical", "High"), db.list().map { it.severity })
            }
        } finally { context.deleteDatabase(name) }
    }

    @Test fun criticalFindingOpensRedactedDraft() {
        val text = """
            2026-01-04T00:01:00Z action=DENY src=192.0.2.5 dst=10.1.1.2 dpt=22 user=alex status=failed attempts=7
            2026-01-04T00:02:00Z action=ALLOW src=192.0.2.5 dst=10.1.1.2 dpt=22 user=alex status=success
            2026-01-04T00:03:00Z action=ALLOW src=10.1.1.2 dst=203.0.113.55 dpt=443 bytes_out=52428800
        """.trimIndent()
        fun tap(label: String) { screen.onNodeWithText(label).performScrollTo().performClick() }
        tap("Investigate logs")
        screen.onNodeWithTag("logInput").performTextReplacement(text)
        tap("Analyze log")
        screen.waitUntil(15000) { screen.onAllNodesWithTag("triage").fetchSemanticsNodes().isNotEmpty() }
        screen.onNodeWithTag("triage").assertTextEquals("Critical priority")
        screen.onNodeWithTag("coverage").assertTextEquals("3 / 3 lines classified")
        screen.onNodeWithTag("outbound").assertTextContains("50.00 MiB", substring = true)
        tap("Create incident")
        screen.onNodeWithText("Critical").assertIsSelected()
        screen.onNodeWithTag("caseNotes").assertTextContains("T1078", substring = true)
    }
}
