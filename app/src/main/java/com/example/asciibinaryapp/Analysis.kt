package com.example.asciibinaryapp

import java.io.InputStream
import java.net.URI
import java.security.MessageDigest

const val MAX_TEXT = 65536
const val FAILURE_THRESHOLD = 5

data class Findings(
    val lines: Int,
    val failures: Int,
    val successes: Int,
    val repeated: Set<String>,
    val followedBySuccess: Set<String>,
    val addresses: Set<String>,
    val links: Set<String>,
    val hashes: Set<String>
) {
    val severity get() = when {
        followedBySuccess.isNotEmpty() -> "High"
        repeated.isNotEmpty() -> "Medium"
        else -> "Low"
    }

    // Summary deliberately excludes raw logs, identifiers and URL query parameters.
    val summary get() = "$lines lines, $failures failures, $successes successes. " +
        repeated.size + " sources with 5+ failures, " + followedBySuccess.size +
        " followed by a success. " + addresses.size + " IPv4, " + links.size +
        " URLs, " + hashes.size + " hash candidates."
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
        """(?i)\b(?:4625|failed (?:password|login|logon|authentication)|(?:login|logon|authentication) (?:failure|failed)|invalid password)\b"""
    )
    private val success = Regex(
        """(?i)\b(?:4624|accepted (?:password|publickey)|successful (?:login|logon)|(?:login|logon|authentication) (?:success|successful|succeeded))\b"""
    )

    private fun validIp(raw: String): Boolean {
        val parts = raw.split('.')
        return parts.size == 4 && parts.all { it.length in 1..3 && (it.toIntOrNull() ?: -1) in 0..255 }
    }

    // Ordered lab text only. Use the first valid IPv4 on each line as the source.
    fun inspect(text: String): Findings {
        require(text.isNotBlank() && text.length <= MAX_TEXT) { "Enter up to 65,536 characters." }
        val addresses = linkedSetOf<String>()
        val links = linkedSetOf<String>()
        val hashes = linkedSetOf<String>()
        val streak = mutableMapOf<String, Int>()
        val repeated = linkedSetOf<String>()
        val followed = linkedSetOf<String>()
        var lines = 0
        var failures = 0
        var successes = 0
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            lines++
            val ips = ipv4.findAll(line).map { it.value }.filter(::validIp).toList()
            addresses.addAll(ips)
            url.findAll(line).forEach { links.add(it.value.trimEnd('.', ',', ';', ')', ']')) }
            hash.findAll(line).forEach { hashes.add(it.value.lowercase()) }
            val source = ips.firstOrNull()
            if (failed.containsMatchIn(line)) {
                failures++
                if (source != null) {
                    val count = (streak[source] ?: 0) + 1
                    streak[source] = count
                    if (count >= FAILURE_THRESHOLD) repeated.add(source)
                }
            } else if (success.containsMatchIn(line)) {
                successes++
                if (source != null && (streak.remove(source) ?: 0) >= FAILURE_THRESHOLD) {
                    followed.add(source)
                }
            }
        }
        return Findings(lines, failures, successes, repeated, followed, addresses, links, hashes)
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
