package ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import kotlinx.coroutines.delay
import win32.WindowsIdleDetector

@Composable
fun ColorPickerSection(
    currentColorHex: Int,
    onColorSelected: (Int) -> Unit,
    onEyedropperActiveChange: (Boolean) -> Unit
) {
    val initialColor = Color(currentColorHex)
    val initialHsv = remember(currentColorHex) { colorToHsv(initialColor) }

    var hue by remember { mutableStateOf(initialHsv[0]) }
    var sat by remember { mutableStateOf(initialHsv[1]) }
    var value by remember { mutableStateOf(initialHsv[2]) }
    var hexInput by remember(currentColorHex) {
        mutableStateOf(String.format("#%06X", 0xFFFFFF and currentColorHex))
    }
    var isEyedropperOpen by remember { mutableStateOf(false) }
    var colorBeforeEyedropper by remember { mutableStateOf(currentColorHex) }

    LaunchedEffect(currentColorHex) {
        val hsv = colorToHsv(Color(currentColorHex))
        hue = hsv[0]
        sat = hsv[1]
        value = hsv[2]
    }

    fun updateFromHsv(h: Float, s: Float, v: Float) {
        hue = h.coerceIn(0f, 360f)
        sat = s.coerceIn(0f, 1f)
        value = v.coerceIn(0f, 1f)
        val rgb = java.awt.Color.HSBtoRGB(hue / 360f, sat, value)
        onColorSelected(rgb)
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Верхняя строка: пресеты + кнопка Пипетки с тёмным фоном
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val presets = listOf(
                0xFF8CE63C.toInt(), // Салатовый
                0xFF00E5FF.toInt(), // Циан
                0xFFFFB300.toInt(), // Янтарный
                0xFFFF4D4D.toInt(), // Красный
                0xFFFFFFFF.toInt()  // Белый
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                presets.forEach { hex ->
                    val isSelected = currentColorHex == hex
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color.White else Color.Gray,
                                shape = CircleShape
                            )
                            .clickable { onColorSelected(hex) }
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    colorBeforeEyedropper = currentColorHex
                    isEyedropperOpen = true
                    onEyedropperActiveChange(true)
                },
                colors = ButtonDefaults.outlinedButtonColors(
                    backgroundColor = Color(0xFF2C313A),
                    contentColor = Color(0xFFF0F2F5)
                ),
                border = BorderStroke(1.dp, Color(0xFF4A5160)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Text("Пипетка с экрана", color = Color(0xFFF0F2F5), fontSize = 12.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Квадрат Насыщенность / Яркость (Saturation / Value)
        val pureHueColor = Color(java.awt.Color.HSBtoRGB(hue / 360f, 1f, 1f))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, Color(0xFF3A3F4B), RoundedCornerShape(8.dp))
                .pointerInput(hue) {
                    detectTapGestures { offset ->
                        updateFromHsv(
                            hue,
                            offset.x / size.width,
                            1f - (offset.y / size.height)
                        )
                    }
                }
                .pointerInput(hue) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        updateFromHsv(
                            hue,
                            change.position.x / size.width,
                            1f - (change.position.y / size.height)
                        )
                    }
                }
        ) {
            drawRect(brush = Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
            drawRect(brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))

            val markerX = sat * size.width
            val markerY = (1f - value) * size.height
            drawCircle(
                color = Color.White,
                radius = 7f,
                center = Offset(markerX, markerY),
                style = Stroke(width = 2.5f)
            )
            drawCircle(
                color = Color.Black,
                radius = 9f,
                center = Offset(markerX, markerY),
                style = Stroke(width = 1f)
            )
        }

        // Полоса выбора оттенка (Hue 0..360)
        val hueColors = listOf(
            Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red
        )
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .clip(RoundedCornerShape(9.dp))
                .pointerInput(sat, value) {
                    detectTapGestures { offset ->
                        updateFromHsv((offset.x / size.width) * 360f, sat, value)
                    }
                }
                .pointerInput(sat, value) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        updateFromHsv((change.position.x / size.width) * 360f, sat, value)
                    }
                }
        ) {
            drawRect(brush = Brush.horizontalGradient(hueColors))
            val thumbX = (hue / 360f) * size.width
            drawCircle(
                color = Color.White,
                radius = 8f,
                center = Offset(thumbX, size.height / 2f),
                style = Stroke(width = 2.5f)
            )
        }

        // Поле HEX-кода и превью
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(currentColorHex))
                    .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
            )

            OutlinedTextField(
                value = hexInput,
                onValueChange = { raw ->
                    val cleaned = raw.take(7)
                    hexInput = cleaned
                    val parsed = parseHexColor(cleaned)
                    if (parsed != null) {
                        onColorSelected(parsed)
                    }
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    color = Color.White,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                ),
                colors = TextFieldDefaults.outlinedTextFieldColors(
                    focusedBorderColor = Color(currentColorHex),
                    unfocusedBorderColor = Color(0xFF3A3F4B)
                ),
                modifier = Modifier.width(120.dp).height(48.dp)
            )

            val c = Color(currentColorHex)
            Text(
                text = "R:${(c.red * 255).toInt()}  G:${(c.green * 255).toInt()}  B:${(c.blue * 255).toInt()}",
                color = Color(0xFF9AA0AC),
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
        }
    }

    // Компактная верхняя плашка пипетки (без полноэкранного прозрачного окна, которое даёт белый фон)
    if (isEyedropperOpen) {
        ScreenEyedropperBanner(
            initialColorHex = currentColorHex,
            onPreviewColor = { liveHex -> onColorSelected(liveHex) },
            onConfirm = { finalHex ->
                onColorSelected(finalHex)
                isEyedropperOpen = false
                onEyedropperActiveChange(false)
            },
            onCancel = {
                onColorSelected(colorBeforeEyedropper)
                isEyedropperOpen = false
                onEyedropperActiveChange(false)
            }
        )
    }
}

@Composable
private fun ScreenEyedropperBanner(
    initialColorHex: Int,
    onPreviewColor: (Int) -> Unit,
    onConfirm: (Int) -> Unit,
    onCancel: () -> Unit
) {
    var sampledHex by remember { mutableStateOf(initialColorHex) }
    val bannerState = rememberWindowState(
        position = WindowPosition(Alignment.TopCenter),
        size = DpSize(560.dp, 56.dp)
    )

    LaunchedEffect(Unit) {
        // 1. Ждём, пока пользователь отпустит ЛКМ после клика по кнопке "Пипетка с экрана"
        while (WindowsIdleDetector.isLeftMouseDown()) {
            delay(20)
        }
        delay(80)

        // 2. Читаем пиксель под курсором и ждём нового клика ЛКМ или ПКМ/Esc
        while (true) {
            val pixel = WindowsIdleDetector.getColorUnderCursor()
            if (pixel != null && pixel != sampledHex) {
                sampledHex = pixel
                onPreviewColor(pixel)
            }

            if (WindowsIdleDetector.isCancelEyedropperDown()) {
                onCancel()
                break
            }
            if (WindowsIdleDetector.isLeftMouseDown()) {
                onConfirm(sampledHex)
                break
            }
            delay(30)
        }
    }

    Window(
        onCloseRequest = onCancel,
        state = bannerState,
        undecorated = true,
        transparent = false,
        alwaysOnTop = true,
        resizable = false
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF16181D))
                .border(1.5.dp, Color(sampledHex))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(sampledHex))
                        .border(1.5.dp, Color.White, CircleShape)
                )
                Text(
                    text = "Кликните по цвету на экране (${String.format("#%06X", 0xFFFFFF and sampledHex)})",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            TextButton(onClick = onCancel) {
                Text("Отмена (Esc)", color = Color(0xFFFF6B6B), fontSize = 12.sp)
            }
        }
    }
}

private fun colorToHsv(color: Color): FloatArray {
    val argb = color.toArgb()
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    val hsv = FloatArray(3)
    java.awt.Color.RGBtoHSB(r, g, b, hsv)
    return floatArrayOf(hsv[0] * 360f, hsv[1], hsv[2])
}

private fun parseHexColor(text: String): Int? {
    val clean = text.removePrefix("#").trim()
    if (clean.length != 6) return null
    return try {
        (0xFF000000.toInt()) or clean.toInt(16)
    } catch (_: Exception) {
        null
    }
}