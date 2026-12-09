import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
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
    var isScreensaverMode by remember { mutableStateOf(false) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalTime.now()) }

    val digitWidthDp = settings.clockHeightDp * 0.56f
    val digitSpacingDp = settings.clockHeightDp * 0.14f
    val colonWidthDp = settings.clockHeightDp * 0.22f
    val totalWidthDp = digitWidthDp * 4 + digitSpacingDp * 4 + colonWidthDp

    val widgetWindowState = rememberWindowState(
        placement = WindowPlacement.Floating,
        size = DpSize(totalWidthDp.dp, settings.clockHeightDp.dp)
    )

    // Обновляем габариты окна при изменении ползунка размера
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

    // Временный цикл бездействия (пока 10 сек для теста, на следующем шаге переведем на двухступенчатый таймер)
    LaunchedEffect(isSettingsOpen) {
        while (true) {
            now = LocalTime.now()
            isScreensaverMode = !isSettingsOpen && WindowsIdleDetector.getIdleTimeMs() >= 10_000L
            delay(200)
        }
    }

    // 1. ОКНО-ВИДЖЕТ
    if (!isScreensaverMode) {
        Window(
            onCloseRequest = ::exitApplication,
            state = widgetWindowState,
            undecorated = true,
            transparent = true,
            alwaysOnTop = true,
            resizable = false
        ) {
            val currentSettings by rememberUpdatedState(settings)

            LaunchedEffect(window, settings.posX, settings.posY) {
                if (window.x != settings.posX || window.y != settings.posY) {
                    window.setLocation(settings.posX, settings.posY)
                }
            }

            LaunchedEffect(window) {
                window.rootPane.putClientProperty("Window.shadow", false)
                window.background = java.awt.Color(0, 0, 0, 0)
                window.setFocusableWindowState(false)

                var startMouseX = 0
                var startMouseY = 0
                var startWinX = 0
                var startWinY = 0
                var wasDragged = false

                val mouseHandler = object : MouseAdapter() {
                    override fun mousePressed(e: MouseEvent) {
                        when (e.button) {
                            MouseEvent.BUTTON3 -> {
                                // ПКМ по часам открывает окно настроек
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
                        if (e.button == MouseEvent.BUTTON1 && wasDragged && !currentSettings.isPositionLocked) {
                            val updated = currentSettings.copy(posX = window.x, posY = window.y)
                            settings = updated
                            ClockSettings.save(updated)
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
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // 2. ОКНО-СКРИНСЕЙВЕР
    if (isScreensaverMode) {
        val screensaverState = rememberWindowState(placement = WindowPlacement.Fullscreen)

        Window(
            onCloseRequest = ::exitApplication,
            state = screensaverState,
            undecorated = true,
            transparent = false,
            alwaysOnTop = true,
            resizable = false
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                DigitalClockCanvas(
                    now = now,
                    activeColor = settings.activeColor,
                    modifier = Modifier
                        .offset(x = settings.posX.dp, y = settings.posY.dp)
                        .size(width = totalWidthDp.dp, height = settings.clockHeightDp.dp)
                )
            }
        }
    }

    // 3. ОКНО НАСТРОЕК (открывается по ПКМ по часам или из трея)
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