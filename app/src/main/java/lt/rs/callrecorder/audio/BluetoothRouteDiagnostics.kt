package lt.rs.callrecorder.audio

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build

data class AudioRouteReport(
    val activeRoute: String,
    val bluetoothAvailable: Boolean,
    val bluetoothActive: Boolean,
    val bluetoothMicrophoneAvailable: Boolean,
    val details: String
)

object BluetoothRouteDiagnostics {
    fun inspect(context: Context): AudioRouteReport {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val outputs = if (Build.VERSION.SDK_INT >= 23) audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() else emptyList()
        val inputs = if (Build.VERSION.SDK_INT >= 23) audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS).toList() else emptyList()

        val bluetoothOutputTypes = buildSet {
            add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
            add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
            if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        val bluetoothInputTypes = buildSet {
            add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
            if (Build.VERSION.SDK_INT >= 31) add(AudioDeviceInfo.TYPE_BLE_HEADSET)
        }
        val bluetoothOutputs = outputs.filter { it.type in bluetoothOutputTypes }
        val bluetoothInputs = inputs.filter { it.type in bluetoothInputTypes }
        val activeBluetoothRoute = if (Build.VERSION.SDK_INT >= 31) {
            audioManager.communicationDevice?.type in bluetoothOutputTypes
        } else {
            @Suppress("DEPRECATION")
            audioManager.isBluetoothScoOn
        }
        val route = if (Build.VERSION.SDK_INT >= 31) {
            audioManager.communicationDevice?.let { describe(it) }
                ?: "Nenurodytas aktyvus komunikacijos garso maršrutas"
        } else {
            @Suppress("DEPRECATION")
            if (audioManager.isBluetoothScoOn) "Bluetooth HFP/SCO (aktyvus)"
            else "Android nepateikia aktyvaus komunikacijos maršruto"
        }
        val details = buildList {
            if (bluetoothOutputs.isNotEmpty()) add("Garso išvestis: " + bluetoothOutputs.joinToString { describe(it) })
            if (bluetoothInputs.isNotEmpty()) add("Mikrofono įvestis: " + bluetoothInputs.joinToString { describe(it) })
        }.joinToString("\n").ifBlank { "Bluetooth garso įrenginiai šiuo metu neaptikti." }

        return AudioRouteReport(
            activeRoute = route,
            bluetoothAvailable = bluetoothOutputs.isNotEmpty(),
            bluetoothActive = activeBluetoothRoute,
            bluetoothMicrophoneAvailable = bluetoothInputs.isNotEmpty(),
            details = details
        )
    }

    private fun describe(device: AudioDeviceInfo): String = when (device.type) {
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth HFP/SCO (automobilis arba ausinės)"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP (muzikos išvestis)"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Telefono garsiakalbis"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Telefono ausinė"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Laidinės ausinės su mikrofonu"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Laidinės ausinės"
        else -> if (Build.VERSION.SDK_INT >= 31 && device.type == AudioDeviceInfo.TYPE_BLE_HEADSET) "Bluetooth LE ausinės"
        else "Garso įrenginys (type=${device.type})"
    }
}
