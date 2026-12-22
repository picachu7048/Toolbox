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
    val success: Boolean, val before: Int, val after: Int, val reported: Boolean = false,
    val destination: String? = null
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
    val events: List<LoginEvent>,
    val soc: SocEngine.Result
) {
    val escalations = events.filter { it.escalated }
    val peak = events.maxOfOrNull { it.after } ?: 0
    val primary = escalations.maxWithOrNull(compareBy<LoginEvent>({ it.linked }, { it.before }))
        ?: events.maxByOrNull { it.after }
    val anonymous = events.count { !it.linked && !it.reported }
    val rate = if (failures + successes == 0) "N/A" else
        String.format(java.util.Locale.US, "%.1f%%", 100.0 * failures / (failures + successes))
    val matched = (soc.recognized + events.map { it.line }).size
    val insufficient = matched * 2 < lines
    val coverage = "$matched / $lines lines classified"
    val transfer = if (soc.outboundBytes > 0) String.format(java.util.Locale.US,
        "%,.0f bytes (%.2f MiB) in flagged outbound records", soc.outboundBytes.toDouble(),
        soc.outboundBytes / 1048576.0) else null
    private val loginLevel = when {
        escalations.isNotEmpty() -> "High"
        peak >= FAILURE_THRESHOLD -> "Medium"
        else -> "Low"
    }
    private val lead = soc.signals.firstOrNull()?.takeIf {
        SocEngine.rank(it.severity) >= SocEngine.rank(loginLevel)
    }
    val severity = when {
        insufficient && loginLevel == "Low" && SocEngine.rank(soc.severity) <= 1 -> "Unknown"
        else -> lead?.severity ?: loginLevel
    }
    val alert = when {
        severity == "Unknown" -> "Insufficient detection coverage"
        lead != null -> lead.title
        escalations.any { it.linked } -> "Suspected successful brute force"
        escalations.isNotEmpty() -> "Possible brute force · identity missing"
        peak >= FAILURE_THRESHOLD -> "Repeated authentication failures"
        else -> "No threshold reached"
    }
    val explanation = when {
        severity == "Unknown" -> "Fewer than half the lines were recognized. Check the log format before drawing a conclusion."
        lead != null -> lead.explanation
        primary == null -> "No matching rule in the recognized data. Unclassified events still require review."
        primary.escalated && !primary.linked ->
            "A success follows ${primary.before} failures with no identity. Check whether the records belong to the same user."
        primary.escalated -> {
            val basis = when {
                primary.ip == null -> "the same account (source missing)"
                primary.user == null -> "the same source (account missing)"
                else -> "the same source and account"
            }
            "Line ${primary.line} records a success after ${primary.before} failures for $basis. Verify this login."
        }
        peak >= FAILURE_THRESHOLD -> "A counter reached $peak failures. No matching success followed that streak."
        else -> "No sequence reached $FAILURE_THRESHOLD failures before a reset. Check events outside this sample."
    }
    val mapping = buildList<String> {
        if (peak >= FAILURE_THRESHOLD) add("T1110")
        soc.signals.map { it.mapping }.filter { it.isNotBlank() }.forEach { add(it) }
    }.distinct().takeIf { it.isNotEmpty() }?.joinToString(" · ", prefix = "ATT&CK leads · ")
    val actions = buildList<String> {
        addAll(soc.signals.map { it.action }.distinct())
        if (matched < lines) add("Review unsupported lines in the source export.")
        if (events.isNotEmpty()) {
            add("Verify event times, source, destination, account and MFA against the original records.")
            if (escalations.isNotEmpty()) add("Confirm the login with the account owner and review subsequent sessions.")
            else if (peak >= FAILURE_THRESHOLD) add("Check retries, expired credentials and shared gateways.")
        }
        if (isEmpty()) add("Compare with normal activity and confirm the export covers the incident window.")
    }.distinct()

    // Bounded case drafts contain counts, rule names and line numbers only.
    val summary get() = buildString {
        appendLine(alert)
        appendLine("$coverage · $failures failures · $successes successes · $rate failure rate")
        appendLine("Peak $peak · ${escalations.size} threshold sequences ending in success")
        appendLine(explanation)
        transfer?.let { appendLine(it) }
        if (anonymous > 0) appendLine("Missing both identifiers on $anonymous records. Attribution is uncertain.")
        if (events.any { it.reported }) appendLine("Includes reported totals, pending verification.")
        if (soc.missingTimes > 0) appendLine("${soc.missingTimes} firewall rows lack usable timestamps.")
        mapping?.let { appendLine(it) }
        appendLine("${addresses.size} IPv4 · ${links.size} URLs · ${hashes.size} hash candidates")
        soc.signals.take(7).forEach { appendLine("${it.title} · L${it.lines.take(5).joinToString(",")}") }
        if (soc.signals.size > 7 || soc.omitted > 0) appendLine("Additional findings in the source analysis.")
        actions.take(4).forEachIndexed { i, s -> appendLine("${i + 1}. $s") }
    }.trimEnd().let { if (it.length <= 2000) it else it.take(1960) + "\nSummary shortened. Review the log." }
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

    private data class Identity(val ip: String?, val user: String?, val host: String?)
    private val destination = Regex("""(?i)\b(?:dst|dst_ip|dest_ip|host|computer|destination_ip)["']?\s*[:=]\s*["']?([a-z0-9._-]+)""")

    private fun identity(line: String, ips: List<String>): Identity {
        val field = sourceField.find(line) ?: fromField.find(line)
        val ip = if (field != null) {
            field.groupValues[1].removePrefix("::ffff:").substringBefore(':').takeIf(::validIp)
        } else if (destination.containsMatchIn(line)) null else ips.singleOrNull()
        val user = (accountField.find(line) ?: forUser.find(line))?.groupValues?.get(1)
            ?.takeUnless { it == "-" || it.equals("unknown", true) || it.equals("null", true) }
        return Identity(ip, user, destination.find(line)?.groupValues?.get(1))
    }

    // File order, one event per line. Never merge a known account or IP with a
    // missing value. An anonymous sequence is a review signal only.
    fun inspect(text: String): Findings {
        require(text.isNotBlank() && text.length <= MAX_TEXT) { "Enter up to 65,536 characters." }
        val addresses = linkedSetOf<String>()
        val links = linkedSetOf<String>()
        val hashes = linkedSetOf<String>()
        val soc = SocEngine.inspect(text)
        val streak = mutableMapOf<Identity, Int>()
        val repeated = linkedSetOf<String>()
        val followed = linkedSetOf<String>()
        val events = mutableListOf<LoginEvent>()
        var lines = 0
        var failures = soc.firewallFailures
        var successes = soc.firewallSuccesses
        for (record in soc.logins) {
            val event = LoginEvent(record.line, record.time.ifBlank { null }, record.source,
                record.user.ifBlank { null }, record.success, record.before, record.after,
                record.aggregate, record.destination)
            events.add(event)
            if (event.escalated) followed.add(record.source)
            if (event.after >= FAILURE_THRESHOLD) repeated.add(record.source)
        }
        for ((index, line) in text.lineSequence().withIndex()) {
            if (line.isBlank()) continue
            lines++
            val ips = ipv4.findAll(line).map { it.value }.filter(::validIp).toList()
            addresses.addAll(ips)
            url.findAll(line).forEach { links.add(it.value.trimEnd('.', ',', ';', ')', ']')) }
            hash.findAll(line).forEach { hashes.add(it.value.lowercase()) }
            // A recognized firewall or HTTP row must never be reinterpreted as a second login.
            if (index + 1 in soc.structured) continue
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
        return Findings(lines, failures, successes, repeated, followed, addresses, links, hashes, events, soc)
    }

    // A lexical review. No DNS, HTTP requests or reputation lookup.
    fun review(raw: String): Review {
        val text = raw.trim()
        require(text.length in 1..4096) { "Enter an HTTP or HTTPS URL up to 4,096 characters." }
        val uri = runCatching { URI(text) }.getOrNull()
        require(uri != null && uri.scheme?.lowercase() in listOf("http", "https") &&
            !uri.host.isNullOrBlank() && (uri.port == -1 || uri.port in 1..65535) && !uri.rawAuthority.endsWith(":")) {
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
            check(n > 0) { "File provider stopped reading." }
            md.update(buffer, 0, n)
        }
        return md.digest().joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    }

    fun matches(digest: String, expected: String): Boolean {
        val value = expected.trim()
        require(digest.length in listOf(64, 128) && digest.all { it in "0123456789abcdefABCDEF" })
        require(value.length == digest.length && value.all { it in "0123456789abcdefABCDEF" }) {
            "Expected digest must contain " + digest.length + " hex digits."
        }
        return value.equals(digest, ignoreCase = true)
    }
}
