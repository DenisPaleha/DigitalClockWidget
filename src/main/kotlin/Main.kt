import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import java.awt.GraphicsEnvironment
import java.awt.event.InputEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.time.LocalTime
import javax.swing.JWindow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.system.exitProcess

fun main() = application {
    var settings by remember { mutableStateOf(ClockSettings.load()) }
    var isSettingsOpen by remember { mutableStateOf(false) }
    var now by remember { mutableStateOf(LocalTime.now()) }

    val appIcon = remember(settings.activeColor) {
        ClockSettings.loadAppIconPainter(settings.activeColor)
    }

    // Phase 1: reveal clock overlay on top of active windows
    var isClockRevealed by remember { mutableStateOf(false) }
    var shouldFadeInReveal by remember { mutableStateOf(true) }
    var clockAlpha by remember { mutableStateOf(1f) }

    // Phase 2: smooth full-screen dimming
    var isScreenDimming by remember { mutableStateOf(false) }
    var dimAlpha by remember { mutableStateOf(0f) }

    // Burn-in protection: orbital pixel shift after full screen dim
    var pixelShiftX by remember { mutableStateOf(0) }
    var pixelShiftY by remember { mutableStateOf(0) }

    // Quick test modes: 0 — normal, 1 — test reveal, 2 — test dim
    var testMode by remember { mutableStateOf(0) }

    var awtWidgetWindow by remember { mutableStateOf<java.awt.Window?>(null) }
    var dimWindowRef by remember { mutableStateOf<JWindow?>(null) }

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
        awtWidgetWindow?.let { WindowsIdleDetector.enforceTransparentBackground(it) }
    }

    // Global exit hotkey: Ctrl + Alt + Q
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

    // Main idle loop: Phase 1 -> Phase 2 -> Orbital pixel shift
    LaunchedEffect(
        settings.clockRevealDelayMin,
        settings.screenDimDelayMin,
        settings.fadeDurationSec,
        settings.isPixelShiftEnabled,
        isSettingsOpen,
        testMode
    ) {
        val revealThresholdMs = when (testMode) {
            1 -> 3_000L
            2 -> 1_000L
            else -> settings.clockRevealDelayMin * 60_000L
        }
        val dimThresholdMs = when (testMode) {
            2 -> 3_000L
            else -> revealThresholdMs + settings.screenDimDelayMin * 60_000L
        }
        val fadeDurationMs = settings.fadeDurationSec * 1000L

        while (true) {
            now = LocalTime.now()
            val idleMs = WindowsIdleDetector.getIdleTimeMs()

            if (testMode != 0 && idleMs < 400L && (isClockRevealed || isScreenDimming)) {
                testMode = 0
            }

            if (!isSettingsOpen && idleMs >= revealThresholdMs) {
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

                // Phase 2: screen dimming
                if (idleMs >= dimThresholdMs) {
                    isScreenDimming = true
                    val elapsedDimMs = idleMs - dimThresholdMs
                    dimAlpha = if (fadeDurationMs <= 0L) {
                        1f
                    } else {
                        (elapsedDimMs.toFloat() / fadeDurationMs.toFloat()).coerceIn(0f, 1f)
                    }

                    // Burn-in protection: start orbital shift only AFTER full dim
                    if (settings.isPixelShiftEnabled && dimAlpha >= 1f) {
                        val afterFullDimMs = (elapsedDimMs - fadeDurationMs).coerceAtLeast(0L)
                        val orbitPeriodMs = if (testMode == 2) 12_000.0 else 240_000.0
                        val radiusPx = 5.0
                        val angle = 2.0 * PI * (afterFullDimMs / orbitPeriodMs)
                        pixelShiftX = (cos(angle) * radiusPx).roundToInt()
                        pixelShiftY = (sin(angle) * radiusPx).roundToInt()
                    } else {
                        pixelShiftX = 0
                        pixelShiftY = 0
                    }
                } else {
                    isScreenDimming = false
                    dimAlpha = 0f
                    pixelShiftX = 0
                    pixelShiftY = 0
                }
            } else {
                isClockRevealed = false
                shouldFadeInReveal = true
                clockAlpha = 1f
                isScreenDimming = false
                dimAlpha = 0f
                pixelShiftX = 0
                pixelShiftY = 0
            }

            delay(50)
        }
    }

    // 1. SCREEN DIMMER OVERLAY WINDOW (pure Swing JWindow without Direct3D/Skiko)
    DisposableEffect(isScreenDimming) {
        if (!isScreenDimming) {
            onDispose { }
        } else {
            val screenBounds = GraphicsEnvironment
                .getLocalGraphicsEnvironment()
                .defaultScreenDevice
                .defaultConfiguration
                .bounds

            val dimWindow = JWindow().apply {
                background = java.awt.Color(0, 0, 0)
                contentPane.background = java.awt.Color(0, 0, 0)
                focusableWindowState = false
                isAlwaysOnTop = true
                bounds = screenBounds
                isVisible = true
            }

            dimWindowRef = dimWindow
            WindowsIdleDetector.setWindowOpacity(dimWindow, dimAlpha)
            awtWidgetWindow?.let { WindowsIdleDetector.setWindowOnTop(it, true) }

            onDispose {
                dimWindowRef = null
                dimWindow.isVisible = false
                dimWindow.dispose()
                awtWidgetWindow?.let {
                    if (!isClockRevealed) {
                        WindowsIdleDetector.setWindowOnTop(it, false)
                    }
                }
            }
        }
    }

    // Smooth opacity update without recreating JWindow
    LaunchedEffect(dimWindowRef, dimAlpha) {
        val dimWindow = dimWindowRef ?: return@LaunchedEffect
        WindowsIdleDetector.setWindowOpacity(dimWindow, dimAlpha)
        awtWidgetWindow?.let { WindowsIdleDetector.setWindowOnTop(it, true) }
    }

    // 2. CLOCK WIDGET WINDOW
    // alwaysOnTop оставляем false, так как Z-order управляется напрямую через Win32 API (setWindowOnTop)
    // без пересоздания нативных флагов окна и сброса прозрачности Swing-слоёв.
    Window(
        onCloseRequest = ::exitApplication,
        state = widgetWindowState,
        undecorated = true,
        transparent = true,
        alwaysOnTop = false,
        resizable = false
    ) {
        val currentSettings by rememberUpdatedState(settings)
        val currentRevealed by rememberUpdatedState(isClockRevealed)

        LaunchedEffect(window, isClockRevealed, isScreenDimming) {
            awtWidgetWindow = window
            WindowsIdleDetector.setWindowOnTop(window, isClockRevealed || isScreenDimming)
            delay(50)
            WindowsIdleDetector.enforceTransparentBackground(window)
        }

        LaunchedEffect(window, settings.posX, settings.posY, pixelShiftX, pixelShiftY) {
            val targetX = settings.posX + pixelShiftX
            val targetY = settings.posY + pixelShiftY
            if (window.x != targetX || window.y != targetY) {
                window.setLocation(targetX, targetY)
            }
        }

        LaunchedEffect(window) {
            awtWidgetWindow = window
            window.rootPane.putClientProperty("Window.shadow", false)
            window.setFocusableWindowState(false)
            WindowsIdleDetector.enforceTransparentBackground(window)
            WindowsIdleDetector.setWindowOnTop(window, false)

            window.addWindowListener(object : WindowAdapter() {
                override fun windowActivated(e: WindowEvent?) {
                    WindowsIdleDetector.enforceTransparentBackground(window)
                }

                override fun windowDeactivated(e: WindowEvent?) {
                    WindowsIdleDetector.enforceTransparentBackground(window)
                }
            })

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

    // 3. SETTINGS WINDOW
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
                testMode = 1
            },
            onTestDim = {
                isSettingsOpen = false
                testMode = 2
            },
            onExitApp = { exitProcess(0) },
            onClose = { isSettingsOpen = false }
        )
    }

    Tray(
        icon = appIcon,
        tooltip = "Digital Clock Widget (Right-click — Settings, Ctrl+Alt+Q — Exit)",
        menu = {
            Item("Settings...", onClick = { isSettingsOpen = true })
            Item("Reset Position", onClick = {
                val reset = settings.copy(posX = 120, posY = 120)
                settings = reset
                ClockSettings.save(reset)
            })
            Item("Exit (Ctrl+Alt+Q)", onClick = { exitProcess(0) })
        }
    )
}
