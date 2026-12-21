package com.example.asciibinaryapp

import org.junit.Assert.*
import org.junit.Test

class AnalysisTest {
    private val ip = "192.0.2.18"
    private val failure = "Failed password from $ip\n"

    @Test fun demoLinksSuccessToFiveEarlierFailures() {
        val f = Analysis.inspect(Analysis.example)
        assertEquals(5, f.failures)
        assertEquals(1, f.successes)
        assertEquals(setOf(ip), f.followedBySuccess)
        assertEquals("High", f.severity)
        assertFalse(f.summary.contains(ip))
        assertFalse(f.summary.contains("example.org"))
    }

    @Test fun wrongSourceDoesNotEscalateTheSignal() {
        val f = Analysis.inspect(failure.repeat(5) + "Event ID 4624 198.51.100.1")
        assertTrue(f.followedBySuccess.isEmpty())
        assertEquals("Medium", f.severity)
    }

    @Test fun successResetsTheCounter() {
        val f = Analysis.inspect(failure.repeat(4) + "4624 $ip\n" + failure.repeat(2))
        assertEquals(6, f.failures)
        assertTrue(f.repeated.isEmpty())
        assertEquals("Low", f.severity)
    }

    @Test fun windowsEventsWithoutAnAddressStayUncorrelated() {
        val f = Analysis.inspect("EventID=4625\n".repeat(8) + "EventID=4624")
        assertEquals(8, f.failures)
        assertTrue(f.addresses.isEmpty())
        assertTrue(f.followedBySuccess.isEmpty())
    }

    @Test fun indicatorsAreValidatedAndDeduplicated() {
        val hash = "a".repeat(64)
        val found = Analysis.inspect("$ip $ip 999.2.3.4 https://example.org/a, $hash " + hash.uppercase())
        assertEquals(setOf(ip), found.addresses)
        assertEquals(setOf("https://example.org/a"), found.links)
        assertEquals(setOf(hash), found.hashes)
    }

    @Test fun rejectsEmptyOrOversizedText() {
        assertThrows(IllegalArgumentException::class.java) { Analysis.inspect(" \n") }
        assertThrows(IllegalArgumentException::class.java) { Analysis.inspect("a".repeat(MAX_TEXT + 1)) }
    }

    @Test fun reviewsHostWithoutFollowingLinks() {
        val review = Analysis.review("http://user@192.0.2.2:8080/training")
        assertEquals("192.0.2.2", review.host)
        assertEquals(4, review.flags.size)
        assertTrue(Analysis.review("https://example.org").flags.isEmpty())
        assertThrows(IllegalArgumentException::class.java) { Analysis.review("file:///test") }
    }

    @Test fun longRepeatsAreStillWeak() {
        assertEquals("Weak", Analysis.strength("a".repeat(24)).label)
        assertEquals("Short", Analysis.strength("abcXYZ").label)
        assertEquals("Longer sample", Analysis.strength("violet meadow river 43").label)
    }

    @Test fun sha256ReferenceDigestAndComparison() {
        val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        val digest = Analysis.digest("abc".byteInputStream(), "SHA-256")
        assertEquals(expected, digest)
        assertTrue(Analysis.matches(digest, expected.uppercase()))
        assertFalse(Analysis.matches(digest, "0".repeat(64)))
        assertThrows(IllegalArgumentException::class.java) { Analysis.matches(digest, "bad") }
    }

    @Test fun sha512OfEmptyFile() {
        assertEquals(
            "cf83e1357eefb8bdf1542850d66d8007d620e4050b5715dc83f4a921d36ce9ce" +
                "47d0d13c5d85f2b0ff8318d2877eec2f63b931bd47417a81a538327af927da3e",
            Analysis.digest("".byteInputStream(), "SHA-512")
        )
    }

    @Test fun structuredLoginsAfterFifteenFailuresAreHighPriority() {
        val bad = "2026-12-20T10:15:00Z src_ip=$ip user=demo action=login status=failed\n"
        val ok = "2026-12-20T10:17:30Z src_ip=$ip user=demo action=login status=success"
        val f = Analysis.inspect(bad.repeat(15) + ok)
        assertEquals(15, f.failures)
        assertEquals(1, f.successes)
        assertEquals("High", f.severity)
        assertEquals(setOf(ip), f.followedBySuccess)
    }

    @Test fun twentyFailuresAndASuccessForAnAccountWithoutAnIp() {
        val f = Analysis.inspect("Login failed for user demo\n".repeat(20) + "Login successful for user demo")
        assertEquals("High", f.severity)
        assertTrue(f.addresses.isEmpty())
        assertTrue(f.followedBySuccess.isEmpty())
    }

    @Test fun missingIdentifiersStillRequireReview() {
        val f = Analysis.inspect("Failed login attempt\n".repeat(15) + "Successful login")
        assertEquals("High", f.severity)
        assertTrue(f.followedBySuccess.isEmpty())
    }

    @Test fun sameIpButDifferentAccountCannotConfirmTheSequence() {
        val f = Analysis.inspect("Failed password for alice from $ip\n".repeat(15) +
            "Accepted password for bob from $ip")
        assertEquals("Medium", f.severity)
        assertTrue(f.followedBySuccess.isEmpty())
    }

    @Test fun detailedReportKeepsEvidenceLocalAndCarriesOnlyRedactedNotes() {
        val sample = "\n" + "10:01:00 host=198.51.100.7 src_ip=$ip user=alice login failed\n".repeat(15) +
            "10:04:00 host=198.51.100.7 src_ip=$ip user=alice login successful"
        val f = Analysis.inspect(sample)
        assertEquals("93.8%", f.rate)
        assertEquals("Suspected successful brute force", f.alert)
        val end = f.escalations.single()
        assertEquals(17, end.line)
        assertEquals(15, end.before)
        assertEquals(0, end.after)
        assertEquals("alice", end.user)
        assertEquals("10:04:00", end.time)
        assertEquals(ip, end.ip)
        assertTrue(f.summary.contains("T1110"))
        assertTrue(f.summary.length < 2000)
        listOf("alice", ip, "10:04:00", "198.51.100.7", "src_ip").forEach {
            assertFalse(f.summary.contains(it))
        }
    }

    @Test fun explicitAggregateIsLabelledAndCannotManufactureAnIpMatch() {
        val f = Analysis.inspect("15 failed login attempts followed by 1 successful login")
        assertEquals(15, f.failures)
        assertEquals(1, f.successes)
        assertEquals("High", f.severity)
        assertTrue(f.events.all { it.reported })
        assertTrue(f.summary.contains("reported totals"))
        assertTrue(f.followedBySuccess.isEmpty())
    }

    @Test fun separatesInterleavedAccountsAndResetsOnlyOnMatchingSuccess() {
        val a = "LOGIN_FAILED src=$ip username=a\n"
        val b = "LOGIN_FAILED src=$ip username=b\n"
        val early = Analysis.inspect(a.repeat(3) + b.repeat(3) + "LOGIN_SUCCESS src=$ip username=b")
        assertEquals("Low", early.severity)
        val f = Analysis.inspect(a.repeat(4) + b + "LOGIN_SUCCESS src=$ip username=b\n" +
            a + "LOGIN_SUCCESS src=$ip username=a")
        assertEquals(5, f.peak)
        assertEquals("a", f.escalations.single().user)
        assertEquals(5, f.primary?.before)
    }

    @Test fun unsupportedInputAndNumericNoiseNeverClaimSafety() {
        val f = Analysis.inspect("HTTP 200 request size=4625\nbackup status=failed\nport 4624")
        assertEquals("Unknown", f.severity)
        assertEquals("N/A", f.rate)
        assertTrue(f.events.isEmpty())
        assertNull(f.mapping)
    }

    @Test fun windowsAndJsonFieldsCaptureTheTargetAndSource() {
        val bad = "{\"EventID\":4625,\"TargetUserName\":\"student\",\"IpAddress\":\"$ip\"}\n"
        val ok = "Event ID: 4624 TargetUserName=student Source Network Address: $ip"
        val f = Analysis.inspect(bad.repeat(5) + ok)
        assertEquals(5, f.failures)
        assertEquals(1, f.successes)
        assertEquals("student", f.escalations.single().user)
        assertEquals(setOf(ip), f.followedBySuccess)
    }

    @Test fun noCrossMatchBetweenAnonymousAndKnownIdentities() {
        val f = Analysis.inspect("login failed\n".repeat(15) + "login successful user=alice src=$ip")
        assertEquals("Medium", f.severity)
        assertEquals(15, f.anonymous)
        assertTrue(f.escalations.isEmpty())
        assertEquals(4, Analysis.inspect(failure.repeat(4)).peak)
        assertTrue(Analysis.inspect("login success").escalations.isEmpty())
    }

    @Test fun capacityAndIndicatorBoundaries() {
        val text = "4625\n".repeat(13000).padEnd(MAX_TEXT, ' ')
        assertEquals(13000, Analysis.inspect(text).failures)
        val f = Analysis.inspect((1..45).joinToString("\n") { "192.0.2.$it" })
        assertEquals(45, f.addresses.size)
        val bytes = "abc ".byteInputStream()
        assertFalse(Analysis.matches(Analysis.digest(bytes, "SHA-512"),
            Analysis.digest("abc".byteInputStream(), "SHA-512")))
    }
}
