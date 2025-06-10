package com.example.asciibinaryapp

import android.content.Intent
import android.os.Bundle
import android.util.Base64
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.TopAppBarDefaults.centerAlignedTopAppBarColors
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.asciibinaryapp.ui.theme.AsciiBinaryAppTheme
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            var showSplash by remember { mutableStateOf(true) }

            AsciiBinaryAppTheme {
                if (showSplash) {
                    SplashScreen { showSplash = false }
                } else {
                    CompleteAsciiBinaryApp()
                }
            }
        }
    }
}

@Composable
fun SplashScreen(onTimeout: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(2000)
        onTimeout()
    }
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "ASCII & Binary App",
            fontSize = 28.sp,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CompleteAsciiBinaryApp() {
    var input by remember { mutableStateOf("") }
    var selectedMode by remember { mutableStateOf("ASCII") }
    var output by remember { mutableStateOf("") }
    var reverse by remember { mutableStateOf(false) }
    val history = remember { mutableStateListOf<String>() }

    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current
    var darkMode by remember { mutableStateOf(false) }

    val modes = listOf("ASCII", "Binary", "Hex", "Decimal", "Base64")

    MaterialTheme(colorScheme = if (darkMode) darkColorScheme() else lightColorScheme()) {
        Scaffold(
            topBar = {
                CenterAlignedTopAppBar(
                    title = { Text("ASCII/Binary Tool", fontSize = 20.sp) },
                    colors = centerAlignedTopAppBarColors(containerColor = Color(0xFF1976D2))
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .padding(16.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()), // <-- Scroll enabled
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Dark Mode", fontSize = 14.sp)
                    Switch(checked = darkMode, onCheckedChange = { darkMode = it })
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Reverse Mode", fontSize = 14.sp)
                    Switch(checked = reverse, onCheckedChange = { reverse = it })
                }

                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(if (!reverse) "Enter text..." else "Enter code...") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    modes.forEach { mode ->
                        Button(
                            onClick = { selectedMode = mode },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (selectedMode == mode) Color(0xFF2196F3) else Color.Gray
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(mode)
                        }
                    }
                }

                Button(
                    onClick = {
                        output = if (!reverse) {
                            when (selectedMode) {
                                "ASCII" -> toAsciiCodes(input)
                                "Binary" -> toBinary(input)
                                "Hex" -> toHex(input)
                                "Decimal" -> toDecimal(input)
                                "Base64" -> toBase64(input)
                                else -> ""
                            }
                        } else {
                            try {
                                when (selectedMode) {
                                    "ASCII" -> fromAsciiCodes(input)
                                    "Binary" -> fromBinary(input)
                                    "Hex" -> fromHex(input)
                                    "Decimal" -> fromDecimal(input)
                                    "Base64" -> fromBase64(input)
                                    else -> ""
                                }
                            } catch (e: Exception) {
                                "Invalid input!"
                            }
                        }
                        if (output.isNotBlank()) {
                            history.add(
                                0,
                                "$selectedMode (${if (!reverse) "Text→Code" else "Code→Text"}): ${input.take(20)} ➜ ${output.take(20)}"
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                ) {
                    Text("Convert")
                }

                AnimatedVisibility(visible = output.isNotBlank()) {
                    val isDark = isSystemInDarkTheme()
                    val resultBackground = if (isDark) Color(0xFF2C2C2C) else Color(0xFF5B7E33)
                    val resultTextColor = if (isDark) Color(0xFFE0E0E0) else Color.Black

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(resultBackground, shape = RoundedCornerShape(12.dp))
                            .padding(16.dp)
                    ) {
                        Text("Result:", fontSize = 16.sp, color = resultTextColor)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(output, color = resultTextColor)

                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = {
                                clipboardManager.setText(AnnotatedString(output))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF9C27B0)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Copy")
                        }
                    }
                }

                if (history.isNotEmpty()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text("Conversion History:", fontSize = 16.sp)
                        history.take(3).forEach {
                            Text(text = "• $it", fontSize = 14.sp, color = Color.DarkGray)
                        }
                    }
                }
            }
        }
    }
}

// =================== Conversion Functions ===================

fun toAsciiCodes(input: String): String = input.map { "$it = ${it.code}" }.joinToString("\n")
fun toBinary(input: String): String = input.map { it.code.toString(2).padStart(8, '0') }.joinToString(" ")
fun toHex(input: String): String = input.map { "$it = ${it.code.toString(16).uppercase()}" }.joinToString("\n")
fun toDecimal(input: String): String = input.map { "$it = ${it.code}" }.joinToString("\n")
fun toBase64(input: String): String = Base64.encodeToString(input.toByteArray(), Base64.DEFAULT).trim()

fun fromAsciiCodes(input: String): String = input.lines().mapNotNull {
    val parts = it.split("=").map { part -> part.trim() }
    parts.getOrNull(1)?.toIntOrNull()?.toChar()?.toString()
}.joinToString("")

fun fromBinary(input: String): String = input.split(" ").mapNotNull {
    it.toIntOrNull(2)?.toChar()?.toString()
}.joinToString("")

fun fromHex(input: String): String = input.lines().mapNotNull {
    val parts = it.split("=").map { part -> part.trim() }
    parts.getOrNull(1)?.toIntOrNull(16)?.toChar()?.toString()
}.joinToString("")

fun fromDecimal(input: String): String = input.lines().mapNotNull {
    val parts = it.split("=").map { part -> part.trim() }
    parts.getOrNull(1)?.toIntOrNull()?.toChar()?.toString()
}.joinToString("")

fun fromBase64(input: String): String =
    try { String(Base64.decode(input, Base64.DEFAULT)) } catch (e: Exception) { "Invalid Base64!" }
