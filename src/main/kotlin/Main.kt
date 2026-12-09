import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinUser
import kotlinx.coroutines.delay
import java.awt.Toolkit
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlin.system.exitProcess

private const val IDLE_TIMEOUT_MS = 10_000L

// Коды клавиш для аварийного выхода через WinAPI (Ctrl + Alt + Q)
private const val MOD_ALT = 0x0001
private const val MOD_CONTROL = 0x0002
private const val VK_Q = 0x51
private const val HOTKEY_EXIT_ID = 1001

private val DIGIT_SEGMENTS = arrayOf(
    booleanArrayOf(true, true, true, true, true, true, false),     // 0
    booleanArrayOf(false, true, true, false, false, false, false), // 1
    booleanArrayOf(true, true, false, true, true, false, true),    // 2
    booleanArrayOf(true, true, true, true, false, false, true),    // 3
    booleanArrayOf(false, true, true, false, false, true, true),   // 4
    booleanArrayOf(true, false, true, true, false, true, true),    // 5
    booleanArrayOf(true, false, true, true, true, true, true),     // 6
    booleanArrayOf(true, true, true, false, false, false, false),  // 7
    booleanArrayOf(true, true, true, true, true, true, true),      // 8
    booleanArrayOf(true, true, true, true, false, true, true)      // 9
)

fun getWindowsIdleTimeMs(): Long {
    val lastInputInfo = WinUser.LASTINPUTINFO()
    if (!User32.INSTANCE.GetLastInputInfo(lastInputInfo)) return 0L
    val currentTickCount = Kernel32.INSTANCE.GetTickCount()
    return (currentTickCount - lastInputInfo.dwTime).toLong() and 0xFFFFFFFFL
}

@OptIn(ExperimentalComposeUiApi::class)
fun main() = application {
    var activeColor by remember { mutableStateOf(Color(0xFF8CE63C)) }
    var clockHeightDp by remember { mutableStateOf(110f) }

    var isScreensaverMode by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalTime.now()) }

    // Расчет точных размеров прямоугольника часов в dp
    val digitWidthDp = clockHeightDp * 0.56f
    val digitSpacingDp = clockHeightDp * 0.14f
    val colonWidthDp = clockHeightDp * 0.22f
    val totalWidthDp = digitWidthDp * 4 + digitSpacingDp * 4 + colonWidthDp

    // Состояние окна компактного виджета (хранит его позицию на экране)
    val widgetWindowState = rememberWindowState(
        placement = WindowPlacement.Floating,
        position = WindowPosition(120.dp, 120.dp),
        size = DpSize(totalWidthDp.dp, clockHeightDp.dp)
    )

    // Синхронизируем размер окна виджета при изменении высоты цифр
    LaunchedEffect(totalWidthDp, clockHeightDp) {
        widgetWindowState.size = DpSize(totalWidthDp.dp, clockHeightDp.dp)
    }

    // Глобальная аварийная комбинация клавиш Ctrl + Alt + Q для полного закрытия программы
    LaunchedEffect(Unit) {
        val registered = User32.INSTANCE.RegisterHotKey(null, HOTKEY_EXIT_ID, MOD_CONTROL or MOD_ALT, VK_Q)
        if (registered) {
            val msg = WinUser.MSG()
            while (true) {
                while (User32.INSTANCE.PeekMessage(msg, null, 0, 0, 1)) {
                    if (msg.message == WinUser.WM_HOTKEY && msg.wParam.toInt() == HOTKEY_EXIT_ID) {
                        User32.INSTANCE.UnregisterHotKey(null, HOTKEY_EXIT_ID)
                        exitProcess(0)
                    }
                }
                delay(100)
            }
        }
    }

    // Основной цикл времени и проверки бездействия
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            val idleMs = getWindowsIdleTimeMs()
            isScreensaverMode = idleMs >= IDLE_TIMEOUT_MS
            delay(250)
        }
    }

    // 1. ОКНО-ВИДЖЕТ: показывается только в обычном режиме, прозрачное, строго по размеру цифр
    if (!isScreensaverMode) {
        Window(
            onCloseRequest = ::exitApplication,
            state = widgetWindowState,
            undecorated = true,
            transparent = true,
            alwaysOnTop = true,
            resizable = false
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Transparent)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val currentPos = widgetWindowState.position
                            if (currentPos is WindowPosition.Absolute) {
                                widgetWindowState.position = WindowPosition.Absolute(
                                    x = currentPos.x + dragAmount.x.toDp(),
                                    y = currentPos.y + dragAmount.y.toDp()
                                )
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        // Двойной клик по часам закрывает программу
                        detectTapGestures(onDoubleTap = { exitProcess(0) })
                    }
                    .onKeyEvent { event ->
                        if (event.key == Key.Escape) {
                            exitProcess(0)
                        }
                        false
                    }
            ) {
                DigitalClockCanvas(
                    now = now,
                    activeColor = activeColor,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // 2. ОКНО-СКРИНСЕЙВЕР: появляется только при простое, черный фон на весь экран,
    //    часы рисуются ровно по координатам widgetWindowState.position
    if (isScreensaverMode) {
        val screenSize = remember { Toolkit.getDefaultToolkit().screenSize }
        val screensaverState = rememberWindowState(
            placement = WindowPlacement.Floating,
            position = WindowPosition(0.dp, 0.dp),
            size = DpSize(screenSize.width.dp, screenSize.height.dp)
        )

        Window(
            onCloseRequest = { isScreensaverMode = false },
            state = screensaverState,
            undecorated = true,
            transparent = false, // Непрозрачное черное окно — исключает белый фон Windows
            alwaysOnTop = true,
            resizable = false
        ) {
            val density = LocalDensity.current
            val pos = widgetWindowState.position
            val offsetX = if (pos is WindowPosition.Absolute) with(density) { pos.x.toPx() } else 120f
            val offsetY = if (pos is WindowPosition.Absolute) with(density) { pos.y.toPx() } else 120f

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .onPointerEvent(PointerEventType.Move) { isScreensaverMode = false }
                    .onPointerEvent(PointerEventType.Press) { isScreensaverMode = false }
                    .onKeyEvent { event ->
                        if (event.key == Key.Escape) {
                            isScreensaverMode = false
                        } else {
                            isScreensaverMode = false
                        }
                        true
                    }
            ) {
                DigitalClockCanvas(
                    now = now,
                    activeColor = activeColor,
                    modifier = Modifier
                        .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                        .size(width = totalWidthDp.dp, height = clockHeightDp.dp)
                )
            }
        }
    }

    Tray(
        icon = ColorPainter(activeColor),
        tooltip = "Digital Clock Widget (Ctrl+Alt+Q — выход)",
        menu = {
            Item("Сбросить позицию", onClick = {
                widgetWindowState.position = WindowPosition(120.dp, 120.dp)
            })
            Item("Выход (Ctrl+Alt+Q)", onClick = { exitProcess(0) })
        }
    )
}

@Composable
private fun DigitalClockCanvas(
    now: LocalTime,
    activeColor: Color,
    modifier: Modifier = Modifier
) {
    val h1 = now.hour / 10
    val h2 = now.hour % 10
    val m1 = now.minute / 10
    val m2 = now.minute % 10
    val colonVisible = (now.nano / 500_000_000) == 0
    val inactiveColor = activeColor.copy(alpha = 0.14f)

    Canvas(modifier = modifier) {
        val digitHeightPx = size.height
        val digitWidthPx = digitHeightPx * 0.56f
        val digitSpacingPx = digitHeightPx * 0.14f
        val colonWidthPx = digitHeightPx * 0.22f

        var cursorX = 0f
        val digits = intArrayOf(h1, h2, m1, m2)

        for (i in digits.indices) {
            drawSevenSegmentDigit(
                digit = digits[i],
                topLeft = Offset(cursorX, 0f),
                digitSize = Size(digitWidthPx, digitHeightPx),
                activeColor = activeColor,
                inactiveColor = inactiveColor
            )
            cursorX += digitWidthPx + digitSpacingPx

            if (i == 1) {
                drawColon(
                    topLeft = Offset(cursorX, 0f),
                    areaSize = Size(colonWidthPx, digitHeightPx),
                    color = if (colonVisible) activeColor else inactiveColor
                )
                cursorX += colonWidthPx + digitSpacingPx
            }
        }
    }
}

private fun DrawScope.drawSevenSegmentDigit(
    digit: Int,
    topLeft: Offset,
    digitSize: Size,
    activeColor: Color,
    inactiveColor: Color
) {
    val w = digitSize.width
    val h = digitSize.height
    val t = w * 0.19f
    val halfT = t / 2f
    val gap = t * 0.18f
    val midY = h / 2f
    val activeMask = DIGIT_SEGMENTS[digit.coerceIn(0, 9)]

    fun horizSegment(yCenter: Float, active: Boolean) {
        val color = if (active) activeColor else inactiveColor
        val path = Path().apply {
            moveTo(topLeft.x + halfT + gap, topLeft.y + yCenter)
            lineTo(topLeft.x + t + gap, topLeft.y + yCenter - halfT)
            lineTo(topLeft.x + w - t - gap, topLeft.y + yCenter - halfT)
            lineTo(topLeft.x + w - halfT - gap, topLeft.y + yCenter)
            lineTo(topLeft.x + w - t - gap, topLeft.y + yCenter + halfT)
            lineTo(topLeft.x + t + gap, topLeft.y + yCenter + halfT)
            close()
        }
        drawPath(path, color)
    }

    fun vertSegment(xCenter: Float, yStart: Float, yEnd: Float, active: Boolean) {
        val color = if (active) activeColor else inactiveColor
        val path = Path().apply {
            moveTo(topLeft.x + xCenter, topLeft.y + yStart + gap)
            lineTo(topLeft.x + xCenter + halfT, topLeft.y + yStart + halfT + gap)
            lineTo(topLeft.x + xCenter + halfT, topLeft.y + yEnd - halfT - gap)
            lineTo(topLeft.x + xCenter, topLeft.y + yEnd - gap)
            lineTo(topLeft.x + xCenter - halfT, topLeft.y + yEnd - halfT - gap)
            lineTo(topLeft.x + xCenter - halfT, topLeft.y + yStart + halfT + gap)
            close()
        }
        drawPath(path, color)
    }

    horizSegment(halfT, activeMask[0])
    horizSegment(h - halfT, activeMask[3])
    horizSegment(midY, activeMask[6])

    vertSegment(w - halfT, halfT, midY, activeMask[1])
    vertSegment(w - halfT, midY, h - halfT, activeMask[2])

    vertSegment(halfT, midY, h - halfT, activeMask[4])
    vertSegment(halfT, halfT, midY, activeMask[5])
}

private fun DrawScope.drawColon(
    topLeft: Offset,
    areaSize: Size,
    color: Color
) {
    val dotSize = areaSize.width * 0.65f
    val x = topLeft.x + (areaSize.width - dotSize) / 2f
    val topY = areaSize.height * 0.30f - dotSize / 2f
    val bottomY = areaSize.height * 0.70f - dotSize / 2f

    drawRect(color = color, topLeft = Offset(x, topY), size = Size(dotSize, dotSize))
    drawRect(color = color, topLeft = Offset(x, bottomY), size = Size(dotSize, dotSize))
}