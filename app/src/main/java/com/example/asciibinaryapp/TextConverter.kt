package com.example.asciibinaryapp

import java.nio.charset.CharacterCodingException
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

enum class Mode(val label: String, val example: String) {
    ASCII("ASCII", "S = 83"),
    BINARY("Binary", "01010011 01001111 01000011"),
    HEX("Hex", "53 4F 43"),
    DECIMAL("Decimal", "83 79 67"),
    BASE64("Base64", "U09D")
}

/** Converts a whole value or throws IllegalArgumentException. Never returns partial text. */
@OptIn(ExperimentalEncodingApi::class)
object TextConverter {
    private val spaces = Regex("""\s+""")
    private val assignment = Regex("""(.|\\x[0-9A-F]{2})[ \t]*=[ \t]*([0-9A-Fa-f]{1,5})[ \t]*""")

    fun convert(input: String, mode: Mode, reverse: Boolean = false): String {
        require(input.isNotEmpty()) { "Enter a value to convert." }
        return try {
            if (reverse) decode(input, mode) else encode(input, mode)
        } catch (_: CharacterCodingException) {
            throw IllegalArgumentException("Invalid Unicode text or UTF-8 byte sequence.")
        }
    }

    private fun encode(text: String, mode: Mode): String {
        if (mode == Mode.ASCII) {
            require(text.all { it.code <= 127 }) { "ASCII supports only 0 to 127. Use a UTF-8 mode." }
            return text.map { asciiLabel(it) + " = " + it.code }.joinToString("\n")
        }

        val bytes = text.encodeToByteArray(throwOnInvalidSequence = true)
        return when (mode) {
            Mode.BINARY -> bytes.joinToString(" ") { (it.toInt() and 255).toString(2).padStart(8, '0') }
            Mode.HEX -> bytes.joinToString(" ") { hex(it.toInt() and 255) }
            Mode.DECIMAL -> bytes.joinToString(" ") { (it.toInt() and 255).toString() }
            Mode.BASE64 -> Base64.encode(bytes)
            Mode.ASCII -> error("ASCII was handled above")
        }
    }

    private fun decode(input: String, mode: Mode): String {
        require(input.isNotBlank()) { "Enter encoded data to decode." }
        if (mode == Mode.BASE64) return decodeBase64(input)

        // Support the previous app's character = number output without ignoring bad labels.
        if ('=' in input && mode != Mode.BINARY) return decodeAssignments(input, mode)

        val tokens = input.trim().split(spaces)
        val bytes = ByteArray(tokens.size) { index ->
            val token = tokens[index]
            val position = index + 1
            val value = when (mode) {
                Mode.BINARY -> token.takeIf { it.length == 8 && it.all { c -> c == '0' || c == '1' } }
                    ?.toIntOrNull(2)
                Mode.HEX -> token.takeIf { it.length == 2 && it.all { c -> c in "0123456789ABCDEFabcdef" } }
                    ?.toIntOrNull(16)
                Mode.ASCII, Mode.DECIMAL -> token.takeIf { it.length <= 3 && it.all { c -> c in '0'..'9' } }
                    ?.toIntOrNull()
                Mode.BASE64 -> error("Base64 was handled above")
            }
            val limit = if (mode == Mode.ASCII) 127 else 255
            require(value != null && value in 0..limit) {
                "Invalid " + mode.label + " value at position $position. Example: " + mode.example
            }
            value.toByte()
        }
        return bytes.decodeToString(throwOnInvalidSequence = true)
    }

    private fun decodeAssignments(input: String, mode: Mode): String {
        val radix = if (mode == Mode.HEX) 16 else 10
        val limit = if (mode == Mode.ASCII) 127 else 65535
        val result = buildString {
            input.trimEnd('\r', '\n').lineSequence().forEachIndexed { index, line ->
                val message = "Invalid character or value on line " + (index + 1) + "."
                val match = assignment.matchEntire(line) ?: throw IllegalArgumentException(message)
                val (label, digits) = match.destructured
                val value = digits.toIntOrNull(radix)
                require(value != null && value in 0..limit) { message }
                val character = value.toChar()
                require(label == character.toString() || (value <= 127 && label == asciiLabel(character))) {
                    message
                }
                append(character)
            }
        }
        // Legacy assignments are UTF-16 code units. Reject unpaired surrogates.
        result.encodeToByteArray(throwOnInvalidSequence = true)
        return result
    }

    private fun decodeBase64(input: String): String {
        val compact = input.filterNot { it.isWhitespace() }
        val padded = if ('=' in compact) compact else compact.padEnd((compact.length + 3) / 4 * 4, '=')
        val bytes = try {
            Base64.decode(padded)
        } catch (_: IllegalArgumentException) {
            throw IllegalArgumentException("Invalid Base64 data or padding.")
        }
        require(Base64.encode(bytes) == padded) { "Invalid Base64 data or padding." }
        return bytes.decodeToString(throwOnInvalidSequence = true)
    }

    private fun asciiLabel(c: Char) = if (c.code in 33..126) c.toString() else "\\x" + hex(c.code)
    private fun hex(value: Int) = value.toString(16).uppercase().padStart(2, '0')
}
