package lt.rs.callrecorder.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

data class AudioRouteReport(
    val activeRoute: String,
    val bluetoothAvailable: Boolean,
    val bluetoothActive: Boolean,
    val details: String
)

object BluetoothRouteDiagnostics {
    fun inspect(context: Context): AudioRouteReport {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devices = if (Build.VERSION.SDK_INT >= 23) audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() else emptyList()
        val bluetoothTypes = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        )
        val bluetooth = devices.filter { it.type in bluetoothTypes }
        val active = if (Build.VERSION.SDK_INT >= 31) {
            audioManager.communicationDevice?.let { it.type in bluetoothTypes } ?: false
        } else {
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn
        }
        val route = if (Build.VERSION.SDK_INT >= 31) {
            audioManager.communicationDevice?.let { describe(it) } ?: "Nenurodytas komunikacijos garso maršrutas"
        } else {
            when {
                @Suppress("DEPRECATION")
                audioManager.isBluetoothScoOn -> "Bluetooth SCO (aktyvus)"
                else -> "Android nepateikia aktyvaus komunikacijos maršruto"
            }
        }
        return AudioRouteReport(
            activeRoute = route,
            bluetoothAvailable = bluetooth.isNotEmpty(),
            bluetoothActive = active,
            details = if (bluetooth.isEmpty()) "Bluetooth garso išvesties įrenginys neaptiktas." else
                "Aptikta: " + bluetooth.joinToString { describe(it) }
        )
    }

    private fun describe(device: AudioDeviceInfo): String = when (device.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth HFP/SCO"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Telefono garsiakalbis"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Telefono ausinė"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Laidinės ausinės"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Laidinės ausinės"
        else -> "Garso įrenginys (type=${device.type})"
    }
}
