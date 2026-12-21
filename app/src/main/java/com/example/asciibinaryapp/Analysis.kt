package com.example.asciibinaryapp

import java.io.InputStream
import java.net.URI
import java.security.MessageDigest

const val MAX_TEXT = 65536
const val FAILURE_THRESHOLD = 5

// An entry carries only parsed fields. The original line stays in the input and is
// retrieved on demand by its physical line number, never copied to a case.
data class LoginEvent(
    val line: Int, val time: String?, val ip: String?, val user: String?,
    val success: Boolean, val before: Int, val after: Int, val reported: Boolean = false
) {
    val escalated get() = success && before >= FAILURE_THRESHOLD
    val linked get() = ip != null || user != null
    val reason get() = when {
        escalated && !linked -> "Success after $before failures. Identity unavailable."
        escalated -> "Success after $before failures. Check account activity."
        success -> "Success resets this counter."
        after == FAILURE_THRESHOLD -> "Failure threshold reached."
        after > FAILURE_THRESHOLD -> "Repeated failures."
        else -> "Below threshold."
    }
}

data class Findings(
    val lines: Int,
    val failures: Int,
    val successes: Int,
    val repeated: Set<String>,
    val followedBySuccess: Set<String>,
    val addresses: Set<String>,
    val links: Set<String>,
    val hashes: Set<String>,
    val events: List<LoginEvent>
) {
    val escalations = events.filter { it.escalated }
    val peak = events.maxOfOrNull { it.after } ?: 0
    val primary = escalations.maxWithOrNull(compareBy<LoginEvent>({ it.linked }, { it.before }))
        ?: events.maxByOrNull { it.after }
    val anonymous = events.count { !it.linked && !it.reported }
    val rate = if (failures + successes == 0) "N/A" else
        String.format(java.util.Locale.US, "%.1f%%", 100.0 * failures / (failures + successes))
    val severity = when {
        escalations.isNotEmpty() -> "High"
        peak >= FAILURE_THRESHOLD -> "Medium"
        events.isEmpty() -> "Unknown"
        else -> "Low"
    }
    val alert = when {
        escalations.any { it.linked } -> "Suspected successful brute force"
        escalations.isNotEmpty() -> "Possible brute force · identity missing"
        severity == "Medium" -> "Repeated authentication failures"
        events.isEmpty() -> "No supported login events"
        else -> "No threshold reached"
    }
    val explanation = when {
        primary == null -> "No login pattern recognized. Check the format and supply one event per line."
        primary.escalated && !primary.linked ->
            "A success follows ${primary.before} failures with no identity. They could belong to different users. Verify the original records."
        primary.escalated -> {
            val basis = when {
                primary.ip == null -> "the same account (source missing)"
                primary.user == null -> "the same source (account missing)"
                else -> "the same source and account"
            }
            "Line ${primary.line} records a success after ${primary.before} failures for $basis. Possible account compromise needs verification."
        }
        severity == "Medium" -> "A counter reached $peak failures. No matching success followed that streak."
        else -> "No sequence reached $FAILURE_THRESHOLD failures before a reset. Check coverage and events outside this sample."
    }
    val mapping = if (severity in listOf("Medium", "High"))
        "MITRE ATT&CK · T1110 · Brute Force (suspected)" else null
    val actions = buildList {
        if (events.isEmpty()) {
            add("Check the export format, log source and event order. Retry with the built-in sample.")
        } else {
            add("Check event times, source IP, account, device and MFA against the original logs.")
            if (severity == "High") {
                add("Confirm the login with the account owner. Inspect new sessions, privilege changes and activity after sign-in.")
                add("If compromise is confirmed, escalate, revoke sessions and reset credentials under your response policy.")
            } else if (severity == "Medium") {
                add("Check for retries, expired credentials or a shared address. Look for later successes and related alerts.")
            } else {
                add("Review unrecognized lines and compare with normal activity before closing.")
            }
        }
    }

    // No raw log, address, account, time or URL is persisted by default.
    val summary get() = buildString {
        appendLine(alert)
        appendLine("$lines nonblank lines · $failures failures · $successes successes · $rate failure rate")
        appendLine("Peak $peak · ${escalations.size} threshold sequences ending in success")
        appendLine(explanation)
        if (anonymous > 0) appendLine("Missing both identifiers on $anonymous records. Attribution is uncertain.")
        if (events.any { it.reported }) appendLine("Includes user-reported totals, not individually verified events.")
        mapping?.let { appendLine(it) }
        appendLine("${addresses.size} IPv4 · ${links.size} URLs · ${hashes.size} hash candidates")
        actions.forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
    }.trimEnd()
}

data class Review(val host: String, val flags: List<String>)
data class Strength(val label: String, val guidance: String)

object Analysis {
    val example = (1..5).joinToString("\n") {
        "09:0$it Failed password for demo from 192.0.2.18"
    } + "\n09:07 Accepted password for demo from 192.0.2.18" +
        "\n09:09 Reference https://example.org/training"

    private val ipv4 = Regex("""(?<![\w.])(?:\d{1,3}\.){3}\d{1,3}(?!\w|\.\d)""")
    private val url = Regex("""(?i)\bhttps?://[^\s<>"']+""")
    private val hash = Regex("""(?i)\b(?:[0-9a-f]{128}|[0-9a-f]{64}|[0-9a-f]{40}|[0-9a-f]{32})\b""")
    private val failed = Regex(
        """(?i)\b(?:failed[\s_-]+(?:password|login|logon|authentication|sign[\s_-]?in)|(?:login|logon|sign[\s_-]?in|authentication)[\s_-]+(?:failure|failed|denied|unsuccessful)|invalid (?:password|credentials)|failed to (?:log on|log in|sign in))\b"""
    )
    private val success = Regex(
        """(?i)\b(?:accepted (?:password|publickey)|(?:success|successful)[\s_-]+(?:login|logon|authentication|sign[\s_-]?in)|(?:login|logon|authentication|sign[\s_-]?in)[\s_-]+(?:success|successful|succeeded)|successfully logged (?:on|in)|logged in successfully)\b"""
    )
    private val eventId = Regex("""(?i)\b(?:event[\s_]?id|eventcode)["']?\s*[:=>]?\s*["']?(462[45])\b""")
    private val bareId = Regex("""^\s*(462[45])(?:\s|$)""")
    private val auth = Regex("""(?i)\b(?:login|logon|auth|authentication|sign[\s_-]?in|sshd)\b""")
    private val status = Regex("""(?i)\b(?:status|outcome|result)["']?\s*[:=]\s*["']?(success(?:ful)?|succeeded|failed|failure|denied)\b""")
    private val sourceField = Regex("""(?i)\b(?:src(?:[ _-]?(?:ip|addr|address))?|source(?:[ _-]?(?:ip(?:[ _-]?address)?|network address|address))?|ipaddress|client[ _-]?ip|remote_addr)["']?\s*[:=]\s*["']?([^\s,"';]+)""")
    private val fromField = Regex("""(?i)\bfrom\s+([0-9.]+)(?=[:\s,;]|$)""")
    private val accountField = Regex("""(?i)\b(?:targetusername|target[ _-]?user|user(?:name)?|account(?:[ _-]?name)?)["']?\s*[:=]\s*["']?([\p{L}\p{N}_.@\\$-]{1,128})(?![\p{L}\p{N}_.@\\$-])""")
    private val forUser = Regex("""(?i)\bfor\s+(?:invalid\s+)?(?:user\s+)?([\p{L}\p{N}_.@\\$-]{1,128})\b""")
    private val timestamp = Regex("""\b(?:\d{4}-\d{2}-\d{2}[T ])?\d{2}:\d{2}(?::\d{2}(?:[.,]\d{1,9})?)?(?:Z|[+-]\d{2}:\d{2})?(?!\d)""")
    // Only a complete, explicit description of the sequence is accepted as a summary.
    private val report = Regex("""(?i)^\s*([1-9]\d{0,3})\s+failed\s+login(?:s|\s+attempts)?\s+(?:followed by|then|->)\s+(?:1|one|a)\s+(?:success(?:ful)?(?:\s+login)?|login success(?:ful)?)\.?\s*$""")

    private fun outcome(line: String): Boolean? {
        val id = eventId.find(line) ?: bareId.find(line)
        if (id != null) return id.groupValues[1] == "4624"
        if (failed.containsMatchIn(line)) return false
        if (success.containsMatchIn(line)) return true
        if (!auth.containsMatchIn(line)) return null
        return status.find(line)?.groupValues?.get(1)?.startsWith("succ", ignoreCase = true)
    }

    private fun validIp(raw: String): Boolean {
        val parts = raw.split('.')
        return parts.size == 4 && parts.all { it.length in 1..3 && it.all { c -> c in '0'..'9' } &&
            (it.toIntOrNull() ?: -1) in 0..255 }
    }

    private data class Identity(val ip: String?, val user: String?)

    private fun identity(line: String, ips: List<String>): Identity {
        val field = sourceField.find(line) ?: fromField.find(line)
        val ip = if (field != null) {
            field.groupValues[1].removePrefix("::ffff:").substringBefore(':').takeIf(::validIp)
        } else ips.firstOrNull()
        val user = (accountField.find(line) ?: forUser.find(line))?.groupValues?.get(1)
            ?.takeUnless { it == "-" || it.equals("unknown", true) || it.equals("null", true) }
        return Identity(ip, user)
    }

    // File order, one event per line. Never merge a known account or IP with a
    // missing value. An anonymous sequence is a review signal only.
    fun inspect(text: String): Findings {
        require(text.isNotBlank() && text.length <= MAX_TEXT) { "Enter up to 65,536 characters." }
        val addresses = linkedSetOf<String>()
        val links = linkedSetOf<String>()
        val hashes = linkedSetOf<String>()
        val streak = mutableMapOf<Identity, Int>()
        val repeated = linkedSetOf<String>()
        val followed = linkedSetOf<String>()
        val events = mutableListOf<LoginEvent>()
        var lines = 0
        var failures = 0
        var successes = 0
        for ((index, line) in text.lineSequence().withIndex()) {
            if (line.isBlank()) continue
            lines++
            val ips = ipv4.findAll(line).map { it.value }.filter(::validIp).toList()
            addresses.addAll(ips)
            url.findAll(line).forEach { links.add(it.value.trimEnd('.', ',', ';', ')', ']')) }
            hash.findAll(line).forEach { hashes.add(it.value.lowercase()) }
            val total = report.matchEntire(line)?.groupValues?.get(1)?.toInt()
            if (total != null) {
                failures += total
                successes++
                events.add(LoginEvent(index + 1, null, null, null, false, 0, total, true))
                events.add(LoginEvent(index + 1, null, null, null, true, total, 0, true))
                continue
            }
            val ok = outcome(line) ?: continue
            val key = identity(line, ips)
            val before = streak[key] ?: 0
            val after = if (ok) 0 else before + 1
            if (ok) {
                successes++
                streak.remove(key)
                if (before >= FAILURE_THRESHOLD) key.ip?.let { followed.add(it) }
            } else {
                failures++
                streak[key] = after
                if (after >= FAILURE_THRESHOLD) key.ip?.let { repeated.add(it) }
            }
            events.add(LoginEvent(index + 1, timestamp.find(line)?.value, key.ip, key.user, ok, before, after))
        }
        return Findings(lines, failures, successes, repeated, followed, addresses, links, hashes, events)
    }

    // A lexical review. No DNS, HTTP requests or reputation lookup.
    fun review(raw: String): Review {
        val text = raw.trim()
        require(text.length in 1..4096) { "Enter an HTTP or HTTPS URL up to 4,096 characters." }
        val uri = runCatching { URI(text) }.getOrNull()
        require(uri != null && uri.scheme?.lowercase() in listOf("http", "https") &&
            !uri.host.isNullOrBlank() && uri.port <= 65535) {
            "Use a full HTTP or HTTPS URL with an ASCII or punycode host."
        }
        val host = uri.host.lowercase()
        val flags = buildList {
            if (uri.scheme.equals("http", true)) add("Unencrypted HTTP")
            if (uri.rawUserInfo != null) add("Embedded user information before the host")
            if (validIp(host) || host.startsWith("[")) add("Literal IP address")
            if (host.split('.').any { it.startsWith("xn--") }) add("Punycode label. Verify the domain spelling.")
            if (uri.port !in listOf(-1, 80, 443)) add("Non-standard web port")
            if (host.count { it == '.' } >= 4) add("Many subdomains")
            if (text.length > 200) add("Long URL")
        }
        return Review(host, flags)
    }

    fun strength(sample: String): Strength {
        val n = sample.codePointCount(0, sample.length)
        val lower = sample.lowercase()
        val obvious = sample.toSet().size <= 3 ||
            listOf("password", "qwerty", "123456", "letmein", "admin123").any { it in lower }
        return when {
            n == 0 -> Strength("No sample", "Use an invented sample only.")
            obvious -> Strength("Weak", "Avoid predictable words, sequences and repeated characters.")
            n < 12 -> Strength("Short", "Try a longer, unique passphrase.")
            n < 16 -> Strength("Moderate", "Add unrelated words. Avoid personal details.")
            else -> Strength("Longer sample", "Length helps. Reuse and leaked credentials are not checked.")
        }
    }

    fun digest(bytes: InputStream, algorithm: String): String {
        require(algorithm == "SHA-256" || algorithm == "SHA-512")
        val md = MessageDigest.getInstance(algorithm)
        val buffer = ByteArray(32768)
        while (true) {
            val n = bytes.read(buffer)
            if (n < 0) break
            md.update(buffer, 0, n)
        }
        return md.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }

    fun matches(digest: String, expected: String): Boolean {
        val value = expected.trim()
        require(value.length == digest.length && value.all { it in "0123456789abcdefABCDEF" }) {
            "Expected digest must contain " + digest.length + " hex digits."
        }
        return value.equals(digest, ignoreCase = true)
    }
}
