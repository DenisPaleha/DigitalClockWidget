package model

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import java.io.File
import java.util.Properties
import javax.imageio.ImageIO

data class ClockSettings(
    val posX: Int = 120,
    val posY: Int = 120,
    val colorHex: Int = 0xFF8CE63C.toInt(),
    val clockHeightDp: Float = 110f,
    val clockRevealDelayMin: Int = 5,      // Через сколько минут бездействия проявить часы (1..30)
    val screenDimDelayMin: Int = 30,       // Через сколько минут после часов начать затемнение экрана
    val fadeDurationSec: Int = 15,         // Длительность плавного затухания (0..50 сек)
    val isPositionLocked: Boolean = false, // Заблокировать перетаскивание
    val isPixelShiftEnabled: Boolean = true, // Защита от выгорания (сдвиг пикселей после затухания)
    val isAutoStartEnabled: Boolean = false  // Автозапуск вместе с Windows
) {
    val activeColor: Color
        get() = Color(colorHex)

    companion object {
        private val configDir = File(System.getProperty("user.home"), ".digital-clock-widget")
        private val configFile = File(configDir, "settings.properties")

        fun loadAppIconPainter(fallbackColor: Color): Painter {
            return try {
                val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("icons/app.png")
                    ?: return ColorPainter(fallbackColor)
                val bufferedImage = stream.use { ImageIO.read(it) } ?: return ColorPainter(fallbackColor)
                BitmapPainter(bufferedImage.toComposeImageBitmap())
            } catch (_: Exception) {
                ColorPainter(fallbackColor)
            }
        }

        fun load(): ClockSettings {
            if (!configFile.exists()) return ClockSettings()
            return try {
                val props = Properties().apply {
                    configFile.inputStream().use { load(it) }
                }
                ClockSettings(
                    posX = props.getProperty("posX")?.toFloatOrNull()?.toInt() ?: 120,
                    posY = props.getProperty("posY")?.toFloatOrNull()?.toInt() ?: 120,
                    colorHex = props.getProperty("colorHex")?.toIntOrNull() ?: 0xFF8CE63C.toInt(),
                    clockHeightDp = props.getProperty("clockHeightDp")?.toFloatOrNull() ?: 110f,
                    clockRevealDelayMin = props.getProperty("clockRevealDelayMin")?.toIntOrNull() ?: 5,
                    screenDimDelayMin = props.getProperty("screenDimDelayMin")?.toIntOrNull() ?: 30,
                    fadeDurationSec = props.getProperty("fadeDurationSec")?.toIntOrNull() ?: 15,
                    isPositionLocked = props.getProperty("isPositionLocked")?.toBooleanStrictOrNull() ?: false,
                    isPixelShiftEnabled = props.getProperty("isPixelShiftEnabled")?.toBooleanStrictOrNull() ?: true,
                    isAutoStartEnabled = props.getProperty("isAutoStartEnabled")?.toBooleanStrictOrNull() ?: false
                )
            } catch (_: Exception) {
                ClockSettings()
            }
        }

        fun save(settings: ClockSettings) {
            try {
                if (!configDir.exists()) configDir.mkdirs()
                val props = Properties().apply {
                    setProperty("posX", settings.posX.toString())
                    setProperty("posY", settings.posY.toString())
                    setProperty("colorHex", settings.colorHex.toString())
                    setProperty("clockHeightDp", settings.clockHeightDp.toString())
                    setProperty("clockRevealDelayMin", settings.clockRevealDelayMin.toString())
                    setProperty("screenDimDelayMin", settings.screenDimDelayMin.toString())
                    setProperty("fadeDurationSec", settings.fadeDurationSec.toString())
                    setProperty("isPositionLocked", settings.isPositionLocked.toString())
                    setProperty("isPixelShiftEnabled", settings.isPixelShiftEnabled.toString())
                    setProperty("isAutoStartEnabled", settings.isAutoStartEnabled.toString())
                }
                configFile.outputStream().use { props.store(it, "Digital Clock Widget Settings") }
            } catch (_: Exception) {
            }
        }
    }
}