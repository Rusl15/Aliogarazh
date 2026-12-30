package lt.rs.callrecorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import lt.rs.callrecorder.audio.BluetoothRouteDiagnostics
import lt.rs.callrecorder.audio.MicrophoneRecordingService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { RecorderScreen() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecorderScreen() {
    val context = LocalContext.current
    var recording by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Paruošta MP3 mikrofono įrašymui.") }
    var route by remember { mutableStateOf(BluetoothRouteDiagnostics.inspect(context)) }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT <= 28) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }.toTypedArray()
    }
    fun beginRecording() {
        try {
            context.getSharedPreferences("AliogarazhRecorder", android.content.Context.MODE_PRIVATE).edit()
                .putBoolean("recording", false).putString("status", "Prašoma paleisti įrašymą…").apply()
            ContextCompat.startForegroundService(context, Intent(context, MicrophoneRecordingService::class.java))
            status = "Prašoma paleisti įrašymą…"
        } catch (e: Exception) {
            recording = false
            status = "Nepavyko paleisti įrašymo: ${e.message ?: e.javaClass.simpleName}"
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (requiredPermissions.all { results[it] == true || ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) {
            beginRecording()
        } else {
            status = "Reikalingi leidimai nebuvo suteikti."
        }
    }

    LaunchedEffect(Unit) {
        val prefs = context.getSharedPreferences("AliogarazhRecorder", android.content.Context.MODE_PRIVATE)
        while (true) {
            recording = prefs.getBoolean("recording", false)
            prefs.getString("status", null)?.let { status = it }
            delay(400)
        }
    }

    MaterialTheme {
        Scaffold(topBar = { TopAppBar(title = { Text("Aliogarazh") }) }) { pad ->
            LazyColumn(
                Modifier.fillMaxSize().padding(pad).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text("RS Call Recorder", style = MaterialTheme.typography.headlineSmall)
                    Text(if (recording) "Įrašymas aktyvus" else "Neįrašoma")
                    Text(status)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !recording, onClick = {
                            val missing = requiredPermissions.filter {
                                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                            }
                            if (missing.isEmpty()) beginRecording() else permissionLauncher.launch(missing.toTypedArray())
                        }) { Text("Pradėti įrašą") }
                        OutlinedButton(enabled = recording, onClick = {
                            context.stopService(Intent(context, MicrophoneRecordingService::class.java))
                            status = "Stabdomas įrašymas ir užbaigiamas MP3 failas…"
                        }) { Text("Stabdyti") }
                    }
                    Text("Įrašai saugomi bendrame Music/Aliogarazh aplanke ir lieka telefone pašalinus programėlę.")
                }
                item {
                    Text("Bluetooth diagnostika", style = MaterialTheme.typography.titleLarge)
                    Text("Aktyvus maršrutas: ${route.activeRoute}")
                    Text("Bluetooth įrenginys aptiktas: ${if (route.bluetoothAvailable) "Taip" else "Ne"}")
                    Text("Bluetooth naudojamas pokalbio maršrutui: ${if (route.bluetoothActive) "Taip" else "Nežinoma / ne"}")
                    Text("Bluetooth mikrofono įvestis aptikta: ${if (route.bluetoothMicrophoneAvailable) "Taip" else "Ne"}")
                    Text(route.details)
                    OutlinedButton(onClick = { route = BluetoothRouteDiagnostics.inspect(context) }) {
                        Text("Atnaujinti diagnostiką")
                    }
                    Text("Ši diagnostika nustato garso įrenginį, bet nepatvirtina, kad Android leidžia įrašyti pašnekovo balsą.")
                }
                item {
                    Text("Suderinamumo pastabos", style = MaterialTheme.typography.titleLarge)
                    Text("SIM skambučiai: Android / gamintojo ribojimai.")
                    Text("Telegram ir Messenger: VoIP garso įrašymas negarantuojamas.")
                    Text("Tikrinama Bluetooth mikrofono įvestis, todėl diagnostika skirta automobiliui, ausinėms bei kitiems suderinamiems įrenginiams.")
                }
                item {
                    Text("Įrašai koduojami į tikrą MP3 formatą (LAME, 128 kb/s, mono). Įrašomas mikrofono garsas; pašnekovo garso įrašymas priklauso nuo Android ir įrenginio apribojimų.")
                }
                item {
                    Text("Įrašykite tik teisėtais pagrindais ir informuokite pokalbio dalyvius, kai to reikalauja teisės aktai.")
                }
            }
        }
    }
}
