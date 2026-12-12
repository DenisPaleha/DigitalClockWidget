package ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import model.ClockSettings
import win32.WindowsIdleDetector
import kotlin.math.roundToInt

@Composable
fun SettingsWindow(
    settings: ClockSettings,
    onSettingsChange: (ClockSettings) -> Unit,
    onResetPosition: () -> Unit,
    onTestReveal: () -> Unit = {},
    onTestDim: () -> Unit = {},
    onExitApp: () -> Unit,
    onClose: () -> Unit
) {
    var isEyedropperActive by remember { mutableStateOf(false) }

    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(440.dp, 740.dp)
    )

    val appIcon = remember(settings.activeColor) {
        ClockSettings.loadAppIconPainter(settings.activeColor)
    }

    LaunchedEffect(isEyedropperActive) {
        windowState.isMinimized = isEyedropperActive
    }

    Window(
        onCloseRequest = onClose,
        state = windowState,
        title = "Digital Clock Settings",
        icon = appIcon,
        resizable = false,
        alwaysOnTop = true
    ) {
        val bgDark = Color(0xFF16181D)
        val cardBg = Color(0xFF21242B)
        val accent = settings.activeColor
        val textPrimary = Color(0xFFF0F2F5)
        val textSecondary = Color(0xFF9AA0AC)

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = bgDark
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Widget Settings",
                        color = textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = onExitApp) {
                        Text("Quit App", color = Color(0xFFFF6B6B), fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Scrollable settings list
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 1. CLOCK SIZE
                    SettingsCard(cardBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("1. Clock Size (Height)", color = textPrimary, fontWeight = FontWeight.Medium)
                            Text("${settings.clockHeightDp.roundToInt()} dp", color = accent, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = settings.clockHeightDp,
                            onValueChange = { onSettingsChange(settings.copy(clockHeightDp = it)) },
                            valueRange = 50f..350f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                    }

                    // 2. SEGMENT COLOR (RGB + Eyedropper)
                    SettingsCard(cardBg) {
                        Text("2. Segment Color", color = textPrimary, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.height(8.dp))
                        ColorPickerSection(
                            currentColorHex = settings.colorHex,
                            onColorSelected = { newHex ->
                                onSettingsChange(settings.copy(colorHex = newHex))
                            },
                            onEyedropperActiveChange = { active ->
                                isEyedropperActive = active
                            }
                        )
                    }

                    // 3. REVEAL OVERLAY OVER WINDOWS
                    SettingsCard(cardBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("3. Reveal Over Active Windows", color = textPrimary, fontWeight = FontWeight.Medium)
                            Text("${settings.clockRevealDelayMin} min", color = accent, fontWeight = FontWeight.Bold)
                        }
                        Text(
                            text = "Idle time before the clock smoothly fades in above open windows",
                            color = textSecondary,
                            fontSize = 12.sp
                        )
                        Slider(
                            value = settings.clockRevealDelayMin.toFloat(),
                            onValueChange = { onSettingsChange(settings.copy(clockRevealDelayMin = it.roundToInt())) },
                            valueRange = 1f..30f,
                            steps = 28,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )
                        OutlinedButton(
                            onClick = onTestReveal,
                            colors = ButtonDefaults.outlinedButtonColors(
                                backgroundColor = Color(0xFF2C313A),
                                contentColor = textPrimary
                            ),
                            border = BorderStroke(1.dp, Color(0xFF4A5160)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Test Reveal (in 3s)", fontSize = 12.sp, color = textPrimary)
                        }
                    }

                    // 4. SCREEN DIMMING
                    SettingsCard(cardBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("4. Dim Screen After Reveal", color = textPrimary, fontWeight = FontWeight.Medium)
                            Text("${settings.screenDimDelayMin} min", color = accent, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = settings.screenDimDelayMin.toFloat(),
                            onValueChange = { onSettingsChange(settings.copy(screenDimDelayMin = it.roundToInt())) },
                            valueRange = 1f..60f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Fade-in / Dimming Duration", color = textSecondary, fontSize = 13.sp)
                            Text("${settings.fadeDurationSec} s", color = accent, fontSize = 13.sp)
                        }
                        Slider(
                            value = settings.fadeDurationSec.toFloat(),
                            onValueChange = { onSettingsChange(settings.copy(fadeDurationSec = it.roundToInt())) },
                            valueRange = 0f..50f,
                            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent)
                        )

                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedButton(
                            onClick = onTestDim,
                            colors = ButtonDefaults.outlinedButtonColors(
                                backgroundColor = Color(0xFF2C313A),
                                contentColor = textPrimary
                            ),
                            border = BorderStroke(1.dp, Color(0xFF4A5160)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Test Dimming (in 3s)", fontSize = 12.sp, color = textPrimary)
                        }
                    }

                    // 5. LOCK POSITION
                    SettingsCard(cardBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("5. Lock Position on Desktop", color = textPrimary, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Prevent accidental mouse dragging",
                                    color = textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Switch(
                                checked = settings.isPositionLocked,
                                onCheckedChange = { onSettingsChange(settings.copy(isPositionLocked = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = accent)
                            )
                        }
                    }

                    // 6. BURN-IN PROTECTION (PIXEL SHIFT AFTER FULL DIM)
                    SettingsCard(cardBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("6. OLED Burn-in Protection", color = textPrimary, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Subtle orbital pixel shift after screen reaches full dim",
                                    color = textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Switch(
                                checked = settings.isPixelShiftEnabled,
                                onCheckedChange = { onSettingsChange(settings.copy(isPixelShiftEnabled = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = accent)
                            )
                        }
                    }

                    // 7. RUN AT WINDOWS STARTUP
                    SettingsCard(cardBg) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("7. Launch at Windows Startup", color = textPrimary, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "Start widget automatically when signing in to Windows",
                                    color = textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            Switch(
                                checked = settings.isAutoStartEnabled,
                                onCheckedChange = { enabled ->
                                    WindowsIdleDetector.setAutoStartEnabled(enabled)
                                    onSettingsChange(settings.copy(isAutoStartEnabled = enabled))
                                },
                                colors = SwitchDefaults.colors(checkedThumbColor = accent)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Bottom action buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onResetPosition,
                        colors = ButtonDefaults.outlinedButtonColors(
                            backgroundColor = Color(0xFF2C313A),
                            contentColor = textPrimary
                        ),
                        border = BorderStroke(1.dp, Color(0xFF4A5160))
                    ) {
                        Text("Reset Position", color = textPrimary)
                    }
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(backgroundColor = accent)
                    ) {
                        Text("Done", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    backgroundColor: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(backgroundColor)
            .padding(12.dp),
        content = content
    )
}