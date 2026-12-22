package com.example.asciibinaryapp

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

val severities = listOf("Low", "Medium", "High", "Critical")
val verdicts = listOf("Pending", "True positive", "False positive")

data class Incident(
    val id: Long = 0,
    val title: String = "",
    val source: String = "Manual",
    val severity: String = "Low",
    val verdict: String = "Pending",
    val closed: Boolean = false,
    val notes: String = "",
    val created: Long = System.currentTimeMillis()
) {
    val status get() = if (closed) "Closed" else "Open"
    val date get() = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(created)) + " UTC"
}

// Only explicit case saves reach this database. Keep one connection pool per app process.
class IncidentStore(context: Context, name: String? = "incidents.db") :
    SQLiteOpenHelper(context.applicationContext, name, null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE incidents (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, source TEXT NOT NULL, " +
                "severity TEXT NOT NULL CHECK(severity IN ('Low','Medium','High','Critical')), " +
                "verdict TEXT NOT NULL CHECK(verdict IN ('Pending','True positive','False positive')), " +
                "closed INTEGER NOT NULL CHECK(closed IN (0,1)), notes TEXT NOT NULL, created INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        check(oldVersion == 1 && newVersion == 2)
        // SQLiteOpenHelper wraps upgrades in a transaction. Keep IDs and all existing case fields.
        db.execSQL("ALTER TABLE incidents RENAME TO incidents_v1")
        onCreate(db)
        val fields = "id,title,source,severity,verdict,closed,notes,created"
        db.execSQL("INSERT INTO incidents ($fields) SELECT $fields FROM incidents_v1")
        db.execSQL("UPDATE sqlite_sequence SET seq=MAX(seq, COALESCE(" +
            "(SELECT seq FROM sqlite_sequence WHERE name='incidents_v1'),0)) WHERE name='incidents'")
        db.execSQL("DROP TABLE incidents_v1")
    }

    fun save(item: Incident) {
        require(item.title.isNotBlank() && item.title.length <= 100 && item.notes.length <= 2000)
        require(item.severity in severities && item.verdict in verdicts)
        val values = ContentValues().apply {
            put("title", item.title.trim())
            put("source", item.source)
            put("severity", item.severity)
            put("verdict", item.verdict)
            put("closed", if (item.closed) 1 else 0)
            put("notes", item.notes)
            put("created", item.created)
        }
        if (item.id == 0L) writableDatabase.insertOrThrow("incidents", null, values)
        else check(writableDatabase.update("incidents", values, "id=?", arrayOf(item.id.toString())) == 1)
    }

    fun remove(id: Long) {
        check(writableDatabase.delete("incidents", "id=?", arrayOf(id.toString())) == 1)
    }

    fun list(): List<Incident> = readableDatabase.rawQuery(
        "SELECT id,title,source,severity,verdict,closed,notes,created FROM incidents ORDER BY id DESC", null
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(
                Incident(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getString(3),
                    cursor.getString(4), cursor.getInt(5) == 1, cursor.getString(6), cursor.getLong(7))
            )
        }
    }

    companion object {
        @Volatile private var instance: IncidentStore? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: IncidentStore(context).also { instance = it }
        }
    }
}

object CaseReports {
    private fun field(raw: String): String {
        // Quoting alone does not stop a spreadsheet from interpreting a formula.
        val first = raw.trimStart { it.isWhitespace() || it.isISOControl() || it == '\uFEFF' }.firstOrNull()
        val value = if (first != null && first in "=+-@") "'" + raw else raw
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    fun csv(items: List<Incident>, output: OutputStream) {
        val writer = output.bufferedWriter(Charsets.UTF_8)
        writer.write("ID,Created UTC,Title,Source,Severity,Verdict,Status,Notes\r\n")
        items.forEach { c ->
            val row = listOf(c.id.toString(), c.date, c.title, c.source, c.severity, c.verdict, c.status, c.notes)
            writer.write(row.joinToString(",", transform = ::field) + "\r\n")
        }
        writer.flush()
    }

    fun pdf(items: List<Incident>, output: OutputStream) {
        val ink = Color.rgb(16, 29, 50)
        val teal = Color.rgb(0, 107, 89)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val doc = PdfDocument()
        var number = 0
        var page: PdfDocument.Page? = null
        var y = 820f
        fun nextPage() {
            page?.let { doc.finishPage(it) }
            page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, ++number).create())
            val canvas = checkNotNull(page).canvas
            paint.color = ink
            canvas.drawRect(0f, 0f, 595f, 68f, paint)
            paint.color = Color.WHITE
            paint.textSize = 19f
            paint.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText("Toolbox   /   Incident register", 36f, 42f, paint)
            paint.textSize = 10f
            paint.color = teal
            canvas.drawText("LOCAL EXPORT     /     " + items.size + " cases     /     Page " + number, 36f, 813f, paint)
            y = 98f
        }
        fun line(text: String, heading: Boolean = false) {
            for (part in text.lineSequence()) {
                var start = 0
                do {
                    if (y > 780f) nextPage()
                    paint.color = if (heading) teal else ink
                    paint.textSize = if (heading) 14f else 11f
                    paint.typeface = if (heading) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    val count = paint.breakText(part, start, part.length, true, 520f, null)
                    val end = (start + count.coerceAtLeast(1)).coerceAtMost(part.length)
                    checkNotNull(page).canvas.drawText(part.substring(start, end), 36f, y, paint)
                    y += if (heading) 22f else 17f
                    start = end
                } while (start < part.length)
            }
        }
        try {
            nextPage()
            items.forEach { item ->
                if (y > 720f) nextPage()
                line("#" + item.id + "   " + item.title, true)
                line(item.date + "   /   " + item.source + "   /   " + item.severity +
                    "   /   " + item.status + "   /   " + item.verdict)
                if (item.notes.isNotBlank()) line(item.notes)
                y += 17f
            }
            doc.finishPage(checkNotNull(page))
            page = null
            doc.writeTo(output)
        } finally {
            page?.let { doc.finishPage(it) }
            doc.close()
        }
    }
}
