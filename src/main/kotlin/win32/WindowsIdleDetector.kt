package win32

import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.win32.W32APIOptions
import java.awt.Color
import java.awt.MouseInfo
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Window
import javax.swing.JComponent
import javax.swing.RootPaneContainer

object WindowsIdleDetector {
    private const val MOD_ALT = 0x0001
    private const val MOD_CONTROL = 0x0002
    private const val VK_Q = 0x51
    private const val HOTKEY_EXIT_ID = 1001
    private const val VK_LBUTTON = 0x01
    private const val VK_RBUTTON = 0x02
    private const val VK_ESCAPE = 0x1B
    private const val WM_NCLBUTTONDOWN = 0x00A1
    private const val HTCAPTION = 2

    private const val GWL_EXSTYLE = -20
    private const val WS_EX_TRANSPARENT = 0x00000020
    private const val WS_EX_LAYERED = 0x00080000
    private const val LWA_ALPHA = 0x00000002

    private const val RUN_REG_KEY = "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Run"
    private const val APP_REG_NAME = "DigitalClockWidget"

    private val HWND_TOPMOST = WinDef.HWND(Pointer.createConstant(-1L))
    private val HWND_NOTOPMOST = WinDef.HWND(Pointer.createConstant(-2L))
    private val HWND_BOTTOM = WinDef.HWND(Pointer.createConstant(1L))

    private const val SWP_NOSIZE = 0x0001
    private const val SWP_NOMOVE = 0x0002
    private const val SWP_NOZORDER = 0x0004
    private const val SWP_NOACTIVATE = 0x0010
    private const val SWP_FRAMECHANGED = 0x0020

    private const val GA_ROOT = 2

    private val robot: Robot? by lazy {
        try {
            Robot()
        } catch (_: Exception) {
            null
        }
    }

    private interface NativeUser32 : User32 {
        fun ReleaseCapture(): Boolean
        fun WindowFromPoint(point: WinDef.POINT.ByValue): WinDef.HWND?

        companion object {
            val INSTANCE: NativeUser32 = Native.load(
                "user32",
                NativeUser32::class.java,
                W32APIOptions.DEFAULT_OPTIONS
            )
        }
    }

    fun getIdleTimeMs(): Long {
        val lastInputInfo = WinUser.LASTINPUTINFO()
        if (!User32.INSTANCE.GetLastInputInfo(lastInputInfo)) return 0L
        val currentTickCount = Kernel32.INSTANCE.GetTickCount()
        return (currentTickCount - lastInputInfo.dwTime).toLong() and 0xFFFFFFFFL
    }

    /**
     * Принудительно очищает фон AWT/Swing-контейнеров, чтобы не проступала
     * дефолтная тёмно-серая подложка при смене Z-order или перерисовке окна.
     */
    fun enforceTransparentBackground(window: Window) {
        try {
            window.background = Color(0, 0, 0, 0)
            (window as? RootPaneContainer)?.let { container ->
                container.rootPane.isOpaque = false
                container.rootPane.background = Color(0, 0, 0, 0)
                container.contentPane.background = Color(0, 0, 0, 0)
                (container.contentPane as? JComponent)?.isOpaque = false
            }

            val pointer = Native.getComponentPointer(window)
            if (pointer != null && pointer != Pointer.NULL) {
                val hwnd = WinDef.HWND(pointer)
                User32.INSTANCE.SetWindowPos(
                    hwnd,
                    null,
                    0, 0, 0, 0,
                    SWP_NOMOVE or SWP_NOSIZE or SWP_NOZORDER or SWP_NOACTIVATE or SWP_FRAMECHANGED
                )
            }
            window.repaint()
        } catch (_: Exception) {
        }
    }

    /**
     * Устанавливает нативную прозрачность окна через WinAPI (0.0f — полностью прозрачно, 1.0f — непрозрачно).
     * Также делает окно сквозным для кликов мыши (WS_EX_TRANSPARENT), чтобы не перехватывать ввод.
     */
    fun setWindowOpacity(window: Window, alpha: Float) {
        try {
            val hwnd = WinDef.HWND(Native.getComponentPointer(window))
            val exStyle = User32.INSTANCE.GetWindowLong(hwnd, GWL_EXSTYLE)
            val targetStyle = exStyle or WS_EX_LAYERED or WS_EX_TRANSPARENT
            if (exStyle != targetStyle) {
                User32.INSTANCE.SetWindowLong(hwnd, GWL_EXSTYLE, targetStyle)
            }
            val byteAlpha = (alpha.coerceIn(0f, 1f) * 255f).toInt().toByte()
            User32.INSTANCE.SetLayeredWindowAttributes(hwnd, 0, byteAlpha, LWA_ALPHA)
        } catch (_: Exception) {
        }
    }

    /**
     * Переключает слой окна в Windows без захвата фокуса:
     * onTop = true -> поверх всех открытых окон (HWND_TOPMOST)
     * onTop = false -> на уровень рабочего стола под всеми окнами (HWND_BOTTOM)
     */
    fun setWindowOnTop(window: Window, onTop: Boolean) {
        try {
            val hwnd = WinDef.HWND(Native.getComponentPointer(window))
            val flags = SWP_NOMOVE or SWP_NOSIZE or SWP_NOACTIVATE
            if (onTop) {
                User32.INSTANCE.SetWindowPos(hwnd, HWND_TOPMOST, 0, 0, 0, 0, flags)
            } else {
                User32.INSTANCE.SetWindowPos(hwnd, HWND_NOTOPMOST, 0, 0, 0, 0, flags)
                User32.INSTANCE.SetWindowPos(hwnd, HWND_BOTTOM, 0, 0, 0, 0, flags)
            }
            enforceTransparentBackground(window)
        } catch (_: Exception) {
        }
    }

    /**
     * Проверяет, перекрыта ли область часов каким-либо чужим окном.
     * Возвращает true, если хотя бы в одной из 5 точек (центр и углы) сверху находится другое окно.
     */
    fun isClockObscured(ownWindow: Window, bounds: Rectangle): Boolean {
        return try {
            val ownHwnd = WinDef.HWND(Native.getComponentPointer(ownWindow))
            val margin = 8
            val points = listOf(
                Pair(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2),
                Pair(bounds.x + margin, bounds.y + margin),
                Pair(bounds.x + bounds.width - margin, bounds.y + margin),
                Pair(bounds.x + margin, bounds.y + bounds.height - margin),
                Pair(bounds.x + bounds.width - margin, bounds.y + bounds.height - margin)
            )

            for ((px, py) in points) {
                val pt = WinDef.POINT.ByValue().apply {
                    x = px
                    y = py
                }
                val hwndAtPoint = NativeUser32.INSTANCE.WindowFromPoint(pt) ?: continue
                val rootHwnd = User32.INSTANCE.GetAncestor(hwndAtPoint, GA_ROOT) ?: hwndAtPoint
                if (rootHwnd != ownHwnd && !isDesktopWindow(rootHwnd)) {
                    return true
                }
            }
            false
        } catch (_: Exception) {
            true
        }
    }

    private fun isDesktopWindow(hwnd: WinDef.HWND): Boolean {
        val className = CharArray(64)
        val len = User32.INSTANCE.GetClassName(hwnd, className, className.size)
        if (len <= 0) return false
        val name = String(className, 0, len)
        return name == "Progman" || name == "WorkerW" || name == "Shell_TrayWnd"
    }

    fun getColorUnderCursor(): Int? {
        return try {
            val location = MouseInfo.getPointerInfo()?.location ?: return null
            val awtColor = robot?.getPixelColor(location.x, location.y) ?: return null
            (0xFF shl 24) or (awtColor.red shl 16) or (awtColor.green shl 8) or awtColor.blue
        } catch (_: Exception) {
            null
        }
    }

    fun isLeftMouseDown(): Boolean {
        return (User32.INSTANCE.GetAsyncKeyState(VK_LBUTTON).toInt() and 0x8000) != 0
    }

    fun isCancelEyedropperDown(): Boolean {
        val rmb = (User32.INSTANCE.GetAsyncKeyState(VK_RBUTTON).toInt() and 0x8000) != 0
        val esc = (User32.INSTANCE.GetAsyncKeyState(VK_ESCAPE).toInt() and 0x8000) != 0
        return rmb || esc
    }

    fun startNativeWindowDrag(window: Window) {
        try {
            val hwnd = WinDef.HWND(Native.getComponentPointer(window))
            NativeUser32.INSTANCE.ReleaseCapture()
            User32.INSTANCE.SendMessage(
                hwnd,
                WM_NCLBUTTONDOWN,
                WinDef.WPARAM(HTCAPTION.toLong()),
                WinDef.LPARAM(0)
            )
        } catch (_: Exception) {
        }
    }

    fun registerExitHotkey(): Boolean {
        return User32.INSTANCE.RegisterHotKey(null, HOTKEY_EXIT_ID, MOD_CONTROL or MOD_ALT, VK_Q)
    }

    fun pollExitHotkey(): Boolean {
        val msg = WinUser.MSG()
        while (User32.INSTANCE.PeekMessage(msg, null, 0, 0, 1)) {
            if (msg.message == WinUser.WM_HOTKEY && msg.wParam.toInt() == HOTKEY_EXIT_ID) {
                return true
            }
        }
        return false
    }

    fun unregisterExitHotkey() {
        User32.INSTANCE.UnregisterHotKey(null, HOTKEY_EXIT_ID)
    }

    /**
     * Включает или отключает автозапуск приложения в ветке текущего пользователя Windows (без прав администратора).
     */
    fun setAutoStartEnabled(enabled: Boolean): Boolean {
        return try {
            val process = if (enabled) {
                val cmd = resolveLaunchCommand() ?: return false
                ProcessBuilder(
                    "reg", "add", RUN_REG_KEY,
                    "/v", APP_REG_NAME,
                    "/t", "REG_SZ",
                    "/d", cmd,
                    "/f"
                ).start()
            } else {
                ProcessBuilder(
                    "reg", "delete", RUN_REG_KEY,
                    "/v", APP_REG_NAME,
                    "/f"
                ).start()
            }
            process.waitFor() == 0 || !enabled
        } catch (_: Exception) {
            false
        }
    }

    private fun resolveLaunchCommand(): String? {
        val currentCmd = ProcessHandle.current().info().command().orElse(null)
        if (currentCmd != null && currentCmd.endsWith(".exe", ignoreCase = true) &&
            !currentCmd.endsWith("java.exe", ignoreCase = true) &&
            !currentCmd.endsWith("javaw.exe", ignoreCase = true)
        ) {
            return "\"$currentCmd\""
        }

        val codeSource = WindowsIdleDetector::class.java.protectionDomain?.codeSource?.location?.toURI()
        if (codeSource != null) {
            val file = java.io.File(codeSource)
            if (file.isFile && file.name.endsWith(".jar", ignoreCase = true)) {
                val javaHome = System.getProperty("java.home")
                val javaw = java.io.File(javaHome, "bin\\javaw.exe")
                val runner = if (javaw.exists()) javaw.absolutePath else "javaw"
                return "\"$runner\" -jar \"${file.absolutePath}\""
            }
        }
        return null
    }
}