package com.example.asciibinaryapp

import org.junit.Assert.*
import org.junit.Test

class Toolbox3Test {
    private fun regression() = checkNotNull(javaClass.getResourceAsStream("/dummy_firewall_breach.txt"))
        .bufferedReader().use { it.readText() }

    @Test fun firewallIncidentIsCorrelatedCountedAndRedacted() {
        val report = Analysis.inspect(regression())
        assertEquals("Critical", report.severity)
        assertEquals(8, report.matched)
        assertEquals(25, report.failures)
        assertEquals(1, report.successes)
        assertEquals("96.2%", report.rate)
        assertEquals(52428800L, report.soc.outboundBytes)
        assertEquals(25, report.peak)
        assertEquals(6, report.primary?.line)
        assertEquals(2, report.events.size)
        assertTrue(report.summary.contains("50.00 MiB"))
        assertTrue(report.summary.contains("IPS intervention"))
        assertTrue(report.summary.contains("Port scanning"))
        assertTrue(report.summary.length <= 2000)
        listOf("training","10.20.30.8","203.0.113.119","198.51.100.90","10:01:00","LAB").forEach {
            assertFalse(report.summary.contains(it))
        }
    }

    @Test fun rejectLowConfidenceCleanVerdict() {
        val result = Analysis.inspect("login success\n" + "unsupported payload\n".repeat(7))
        assertEquals(1, result.matched)
        assertEquals("Unknown", result.severity)
        assertEquals("Insufficient detection coverage", result.alert)
        assertEquals("Critical", Analysis.inspect(regression() + "\n" + "unknown\n".repeat(10)).severity)
    }

    @Test fun inputOrderAndLineReferences() {
        val data = regression().trim().lines().reversed().joinToString("\r\n")
        val report = Analysis.inspect(data)
        assertEquals("Critical", report.severity)
        assertEquals(3, report.primary?.line)
        assertEquals(2, report.soc.signals.first().lines.last())
    }

    @Test fun unrelatedDestinationsNeverShareAnAuthCounter() {
        val failed = "login failed src=192.0.2.17 user=a host=host1\n"
        val result = Analysis.inspect(failed.repeat(6) + "login successful src=192.0.2.17 user=a host=host2")
        assertTrue(result.escalations.isEmpty())
    }

    @Test fun webOnlySignalDoesNotReportBruteForce() {
        val r = Analysis.inspect("method=GET path=/../test status=404")
        assertEquals("Medium", r.severity)
        assertTrue(r.events.isEmpty())
        assertFalse(r.summary.contains("T1110"))
    }

    @Test fun noLoginByFirewallAllowOrRequestText() {
        val r = Analysis.inspect("action=ALLOW src=192.0.2.19 dst=10.0.0.7 user=test dpt=22\n" +
            "method=POST path=/login_failed status=403")
        assertEquals(0, r.failures)
        assertEquals(0, r.successes)
        assertEquals(2, r.matched)
        assertEquals("Low", r.severity)
    }

    @Test fun errorCasesOnOtherTools() {
        for (url in listOf("https://example.org:0","https://example.org:","https://example.org:65536")) {
            assertThrows(IllegalArgumentException::class.java) { Analysis.review(url) }
        }
        assertThrows(IllegalArgumentException::class.java) { Analysis.matches("","") }
        assertThrows(IllegalStateException::class.java) {
            Analysis.digest(object : java.io.InputStream() {
                override fun read() = -1
                override fun read(b: ByteArray, off: Int, len: Int) = 0
            }, "SHA-256")
        }
    }
}
