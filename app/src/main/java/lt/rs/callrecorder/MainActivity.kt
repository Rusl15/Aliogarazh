package lt.rs.callrecorder

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import lt.rs.callrecorder.audio.MicrophoneRecordingService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { RecorderScreen() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecorderScreen() {
    val context = LocalContext.current
    var recording by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Paruošta testiniam mikrofono įrašymui.") }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            ContextCompat.startForegroundService(context, Intent(context, MicrophoneRecordingService::class.java))
            recording = true
            status = "Įrašomas mikrofonas. Pašnekovo garsas gali būti neįrašytas."
        } else status = "Mikrofono leidimas nesuteiktas."
    }
    MaterialTheme {
        Scaffold(topBar = { TopAppBar(title = { Text("Aliogarazh") }) }) { pad ->
            LazyColumn(Modifier.fillMaxSize().padding(pad).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                item {
                    Text("RS Call Recorder", style = MaterialTheme.typography.headlineSmall)
                    Text(if (recording) "Įrašymas aktyvus" else "Neįrašoma")
                    Text(status)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(enabled = !recording, onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                ContextCompat.startForegroundService(context, Intent(context, MicrophoneRecordingService::class.java))
                                recording = true
                                status = "Įrašomas mikrofonas. Pašnekovo garsas gali būti neįrašytas."
                            } else permission.launch(Manifest.permission.RECORD_AUDIO)
                        }) { Text("Pradėti įrašą") }
                        OutlinedButton(enabled = recording, onClick = {
                            context.stopService(Intent(context, MicrophoneRecordingService::class.java))
                            recording = false
                            status = "Įrašymas sustabdytas."
                        }) { Text("Stabdyti") }
                    }
                }
                item {
                    Text("Suderinamumo pastabos", style = MaterialTheme.typography.titleLarge)
                    Text("SIM skambučiai: Android / gamintojo ribojimai.")
                    Text("Telegram ir Messenger: VoIP garso įrašymas negarantuojamas.")
                    Text("Bluetooth laisvų rankų įranga: abiejų pusių įrašymas turi būti tikrinamas realiame telefone ir automobilyje.")
                }
                item { Text("Įrašykite tik teisėtais pagrindais ir informuokite pokalbio dalyvius, kai to reikalauja teisės aktai.", style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
