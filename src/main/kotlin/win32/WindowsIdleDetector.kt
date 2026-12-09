package win32

import com.sun.jna.Native
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.win32.W32APIOptions
import java.awt.MouseInfo
import java.awt.Robot
import java.awt.Window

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

    private val robot: Robot? by lazy {
        try {
            Robot()
        } catch (_: Exception) {
            null
        }
    }

    private interface NativeUser32 : User32 {
        fun ReleaseCapture(): Boolean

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
     * Возвращает ARGB-цвет пикселя экрана прямо под курсором мыши
     */
    fun getColorUnderCursor(): Int? {
        return try {
            val location = MouseInfo.getPointerInfo()?.location ?: return null
            val awtColor = robot?.getPixelColor(location.x, location.y) ?: return null
            (0xFF shl 24) or (awtColor.red shl 16) or (awtColor.green shl 8) or awtColor.blue
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Проверяет глобальное нажатие кнопок мыши или Esc для пипетки:
     *  1  -> нажата левая кнопка мыши (подтвердить выбор)
     * -1  -> нажата правая кнопка мыши или Esc (отмена)
     *  0  -> ничего не нажато
     */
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
}