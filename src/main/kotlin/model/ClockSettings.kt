package model

import androidx.compose.ui.graphics.Color
import java.io.File
import java.util.Properties

data class ClockSettings(
    val posX: Int = 120,
    val posY: Int = 120,
    val colorHex: Int = 0xFF8CE63C.toInt(),
    val clockHeightDp: Float = 110f,
    val idleTimeoutSec: Int = 10
) {
    val activeColor: Color
        get() = Color(colorHex)

    companion object {
        private val configDir = File(System.getProperty("user.home"), ".digital-clock-widget")
        private val configFile = File(configDir, "settings.properties")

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
                    idleTimeoutSec = props.getProperty("idleTimeoutSec")?.toIntOrNull() ?: 10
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
                    setProperty("idleTimeoutSec", settings.idleTimeoutSec.toString())
                }
                configFile.outputStream().use { props.store(it, "Digital Clock Widget Settings") }
            } catch (_: Exception) {
            }
        }
    }
}