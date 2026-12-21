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
}
