import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import kotlinx.coroutines.delay
import model.ClockSettings
import ui.DigitalClockCanvas
import ui.SettingsWindow
import win32.WindowsIdleDetector
import java.awt.Component
import java.awt.Container
import java.awt.event.InputEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.time.LocalTime
import kotlin.system.exitProcess

fun main() = application {
    var settings by remember { mutableStateOf(ClockSettings.load()) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    var awtWidgetWindow by remember { mutableStateOf<java.awt.Window?>(null) }
    var shouldFadeInReveal by remember { mutableStateOf(true) }

    // Состояние Фазы 1: проявление часов поверх открытых окон
    var isClockRevealed by remember { mutableStateOf(false) }
    var clockAlpha by remember { mutableStateOf(1f) }

    // Для быстрого теста из настроек (закрывает настройки и ставит порог 3 секунды до первого движения мыши)
    var testRevealMode by remember { mutableStateOf(false) }

    val digitWidthDp = settings.clockHeightDp * 0.56f
    val digitSpacingDp = settings.clockHeightDp * 0.14f
    val colonWidthDp = settings.clockHeightDp * 0.22f
    val totalWidthDp = digitWidthDp * 4 + digitSpacingDp * 4 + colonWidthDp

    val widgetWindowState = rememberWindowState(
        placement = WindowPlacement.Floating,
        size = DpSize(totalWidthDp.dp, settings.clockHeightDp.dp)
    )

    LaunchedEffect(totalWidthDp, settings.clockHeightDp) {
        widgetWindowState.size = DpSize(totalWidthDp.dp, settings.clockHeightDp.dp)
    }

    // Глобальный хоткей Ctrl + Alt + Q
    LaunchedEffect(Unit) {
        if (WindowsIdleDetector.registerExitHotkey()) {
            while (true) {
                if (WindowsIdleDetector.pollExitHotkey()) {
                    WindowsIdleDetector.unregisterExitHotkey()
                    exitProcess(0)
                }
                delay(100)
            }
        }
    }

    // Основной цикл времени и расчёта плавного проявления часов
    LaunchedEffect(settings.clockRevealDelayMin, settings.fadeDurationSec, isSettingsOpen, testRevealMode) {
        val revealThresholdMs = if (testRevealMode) {
            3_000L
        } else {
            settings.clockRevealDelayMin * 60_000L
        }
        val fadeDurationMs = settings.fadeDurationSec * 1000L

        while (true) {
            now = LocalTime.now()
            val idleMs = WindowsIdleDetector.getIdleTimeMs()

            // Любое действие пользователя (idleMs < 500 мс) мгновенно сбрасывает тестовый режим и прячет часы на рабочий стол
            if (testRevealMode && idleMs < 400L && isClockRevealed) {
                testRevealMode = false
            }

            if (!isSettingsOpen && idleMs >= revealThresholdMs) {
                // В момент первого срабатывания проверяем, закрыты ли часы окнами
                if (!isClockRevealed) {
                    val win = awtWidgetWindow
                    shouldFadeInReveal = if (win != null) {
                        WindowsIdleDetector.isClockObscured(win, win.bounds)
                    } else {
                        true
                    }
                }
                isClockRevealed = true

                clockAlpha = if (!shouldFadeInReveal || fadeDurationMs <= 0L) {
                    1f
                } else {
                    val elapsedRevealMs = idleMs - revealThresholdMs
                    (elapsedRevealMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
                }
            } else {
                isClockRevealed = false
                shouldFadeInReveal = true
                clockAlpha = 1f
            }

            delay(50)
        }
    }

    // ОКНО-ВИДЖЕТ
    Window(
        onCloseRequest = ::exitApplication,
        state = widgetWindowState,
        undecorated = true,
        transparent = true,
        alwaysOnTop = isClockRevealed,
        resizable = false
    ) {
        val currentSettings by rememberUpdatedState(settings)
        val currentRevealed by rememberUpdatedState(isClockRevealed)

        // Синхронизируем Z-порядок окна в Windows при изменении режима проявления
        LaunchedEffect(window, isClockRevealed) {
            WindowsIdleDetector.setWindowOnTop(window, isClockRevealed)
        }

        LaunchedEffect(window, settings.posX, settings.posY) {
            if (window.x != settings.posX || window.y != settings.posY) {
                window.setLocation(settings.posX, settings.posY)
            }
        }

        LaunchedEffect(window) {
            window.rootPane.putClientProperty("Window.shadow", false)
            window.background = java.awt.Color(0, 0, 0, 0)
            window.setFocusableWindowState(false)
            awtWidgetWindow = window
            WindowsIdleDetector.setWindowOnTop(window, false)

            var startMouseX = 0
            var startMouseY = 0
            var startWinX = 0
            var startWinY = 0
            var wasDragged = false

            val mouseHandler = object : MouseAdapter() {
                override fun mousePressed(e: MouseEvent) {
                    when (e.button) {
                        MouseEvent.BUTTON3 -> {
                            isSettingsOpen = true
                        }
                        MouseEvent.BUTTON1 -> {
                            if (e.clickCount == 2) {
                                exitProcess(0)
                            }
                            startMouseX = e.xOnScreen
                            startMouseY = e.yOnScreen
                            startWinX = window.x
                            startWinY = window.y
                            wasDragged = false
                        }
                    }
                }

                override fun mouseDragged(e: MouseEvent) {
                    if (currentSettings.isPositionLocked) return
                    if ((e.modifiersEx and InputEvent.BUTTON1_DOWN_MASK) != 0) {
                        val dx = e.xOnScreen - startMouseX
                        val dy = e.yOnScreen - startMouseY
                        if (dx != 0 || dy != 0) {
                            wasDragged = true
                            window.setLocation(startWinX + dx, startWinY + dy)
                        }
                    }
                }

                override fun mouseReleased(e: MouseEvent) {
                    if (e.button == MouseEvent.BUTTON1) {
                        if (wasDragged && !currentSettings.isPositionLocked) {
                            val updated = currentSettings.copy(posX = window.x, posY = window.y)
                            settings = updated
                            ClockSettings.save(updated)
                        }
                        // Возвращаем окно на слой рабочего стола, чтобы после клика оно не висело поверх окон
                        if (!currentRevealed) {
                            WindowsIdleDetector.setWindowOnTop(window, false)
                        }
                    }
                }
            }

            fun attachListener(comp: Component) {
                comp.addMouseListener(mouseHandler)
                comp.addMouseMotionListener(mouseHandler)
                if (comp is Container) {
                    comp.components.forEach { attachListener(it) }
                }
            }
            attachListener(window)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
        ) {
            DigitalClockCanvas(
                now = now,
                activeColor = settings.activeColor,
                alpha = clockAlpha,
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    // ОКНО НАСТРОЕК
    if (isSettingsOpen) {
        SettingsWindow(
            settings = settings,
            onSettingsChange = { updated ->
                settings = updated
                ClockSettings.save(updated)
            },
            onResetPosition = {
                val reset = settings.copy(posX = 120, posY = 120)
                settings = reset
                ClockSettings.save(reset)
            },
            onTestReveal = {
                isSettingsOpen = false
                testRevealMode = true
            },
            onExitApp = { exitProcess(0) },
            onClose = { isSettingsOpen = false }
        )
    }

    Tray(
        icon = ColorPainter(settings.activeColor),
        tooltip = "Digital Clock Widget (ПКМ — настройки, Ctrl+Alt+Q — выход)",
        menu = {
            Item("Настройки...", onClick = { isSettingsOpen = true })
            Item("Сбросить позицию", onClick = {
                val reset = settings.copy(posX = 120, posY = 120)
                settings = reset
                ClockSettings.save(reset)
            })
            Item("Выход (Ctrl+Alt+Q)", onClick = { exitProcess(0) })
        }
    )
}