package com.example.asciibinaryapp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class TextConverterTest {
    private fun encode(text: String, mode: Mode) = TextConverter.convert(text, mode)
    private fun decode(text: String, mode: Mode) = TextConverter.convert(text, mode, reverse = true)

    private fun checkRoundTrip(text: String, mode: Mode) {
        assertEquals(mode.label, text, decode(encode(text, mode), mode))
    }

    private fun reject(text: String, mode: Mode) {
        assertThrows(IllegalArgumentException::class.java) { decode(text, mode) }
    }

    @Test fun knownValuesInEveryMode() {
        assertEquals("S = 83\nO = 79\nC = 67", encode("SOC", Mode.ASCII))
        assertEquals("01010011 01001111 01000011", encode("SOC", Mode.BINARY))
        assertEquals("53 4F 43", encode("SOC", Mode.HEX))
        assertEquals("83 79 67", encode("SOC", Mode.DECIMAL))
        assertEquals("U09D", encode("SOC", Mode.BASE64))
    }

    @Test fun allAsciiValuesRoundTripIncludingControlsAndEquals() {
        val ascii = (0..127).map { it.toChar() }.joinToString("")
        for (mode in Mode.entries) checkRoundTrip(ascii, mode)
    }

    @Test fun whitespaceOnlyTextIsData() {
        for (mode in Mode.entries) checkRoundTrip(" \n\t\r ", mode)
    }

    @Test fun unicodeUsesUtf8BytesAndPreservesEmojiAndCombiningMarks() {
        assertEquals("C3 A9", encode("é", Mode.HEX))
        assertEquals("195 169", encode("é", Mode.DECIMAL))
        assertEquals("11000011 10101001", encode("é", Mode.BINARY))
        assertEquals("w6k=", encode("é", Mode.BASE64))
        for (mode in Mode.entries.filterNot { it == Mode.ASCII }) {
            checkRoundTrip("नमस्ते বাংলা 🔍 e\u0301\n= \t", mode)
        }
    }

    @Test fun rawNumericValuesAcceptWhitespaceAndLowercaseHex() {
        assertEquals("SOC", decode(" 53  4f\n43 ", Mode.HEX))
        assertEquals("SOC", decode("83\t79\n67", Mode.DECIMAL))
        assertEquals("SOC", decode("83 79 67", Mode.ASCII))
        assertEquals("AB", decode("01000001\t01000010", Mode.BINARY))
    }

    @Test fun legacyAssignmentsCheckBothSidesAndPreserveEquals() {
        assertEquals("SOC", decode("S = 53\r\nO = 4F\r\nC = 43\n", Mode.HEX))
        assertEquals("= ", decode("= = 61\n  = 32", Mode.ASCII))
        assertEquals("é", decode("é = 233", Mode.DECIMAL))
        assertEquals("é", decode("é = E9", Mode.HEX))
        reject("S = 53\nX = 4F", Mode.HEX)
        reject("A = 65\nbad\nB = 66", Mode.ASCII)
        reject("A = 65536", Mode.DECIMAL)
    }

    @Test fun asciiRejectsNonAsciiInsteadOfTruncating() {
        assertThrows(IllegalArgumentException::class.java) { encode("é", Mode.ASCII) }
        reject("128", Mode.ASCII)
        reject("é = 233", Mode.ASCII)
    }

    @Test fun invalidTokenStopsTheWholeConversionAndReportsItsPosition() {
        val problem = assertThrows(IllegalArgumentException::class.java) {
            decode("01000001 bad 01000010", Mode.BINARY)
        }
        assertTrue(problem.message.orEmpty().contains("position 2"))
        for (value in listOf("1", "010000012", "0000000x", "111111111")) reject(value, Mode.BINARY)
        for (value in listOf("4", "0x41", "GG", "41 zz 42", "100", "-1")) reject(value, Mode.HEX)
        for (value in listOf("256", "65 -1", "+10", "9999999999999", "65.0")) reject(value, Mode.DECIMAL)
    }

    @Test fun invalidUtf8AndUnpairedSurrogatesAreRejected() {
        reject("C3 28", Mode.HEX)
        reject("255", Mode.DECIMAL)
        reject("11111111", Mode.BINARY)
        reject("/w==", Mode.BASE64)
        assertThrows(IllegalArgumentException::class.java) { encode("\uD800", Mode.HEX) }
    }

    @Test fun base64AcceptsWrappedOrUnpaddedTextButRejectsBadPadding() {
        assertEquals("S", decode("Uw", Mode.BASE64))
        assertEquals("SOC", decode("U0\n9D", Mode.BASE64))
        assertEquals("S", decode("Uw==", Mode.BASE64))
        for (value in listOf("!", "U", "U===", "Uw=", "Ux==", "Uw===", "Uw==Uw==")) {
            reject(value, Mode.BASE64)
        }
        checkRoundTrip("Toolbox".repeat(50), Mode.BASE64)
    }

    @Test fun emptyInputsAndBlankEncodedValuesFail() {
        for (mode in Mode.entries) {
            assertThrows(IllegalArgumentException::class.java) { encode("", mode) }
            reject("", mode)
            reject(" \n\t", mode)
        }
    }
}
