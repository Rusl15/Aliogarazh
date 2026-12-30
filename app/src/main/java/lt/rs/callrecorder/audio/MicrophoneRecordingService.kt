package lt.rs.callrecorder.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import net.qiujuer.lame.Lame
import net.qiujuer.lame.LameOutputStream
import java.io.BufferedOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Records microphone PCM and encodes it to real MPEG Layer III audio using LAME.
 * Files are written directly to the shared Music/Aliogarazh folder.
 */
class MicrophoneRecordingService : Service() {
    private var audioRecord: AudioRecord? = null
    private var recordingThread: Thread? = null
    private var outputUri: Uri? = null
    private var legacyOutputFile: File? = null
    private val isRecording = AtomicBoolean(false)
    @Volatile private var stopRequested = false

    private fun report(active: Boolean, message: String) {
        getSharedPreferences("AliogarazhRecorder", MODE_PRIVATE).edit()
            .putBoolean("recording", active).putString("status", message).apply()
    }

    override fun onCreate() {
        super.onCreate()
        report(false, "Paleidžiamas MP3 įrašymas…")
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel("rec", "Įrašymas", NotificationManager.IMPORTANCE_LOW))
        }
        startForeground(
            1,
            NotificationCompat.Builder(this, "rec")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Aliogarazh")
                .setContentText("MP3 įrašymas į Music/Aliogarazh")
                .setOngoing(true)
                .build()
        )
        startRecording()
    }

    private fun createPublicOutput(): Boolean {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "Aliogarazh_$stamp.mp3"
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                    put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/Aliogarazh")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
                outputUri = contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                outputUri != null
            } else {
                @Suppress("DEPRECATION")
                val music = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC)
                val directory = File(music, "Aliogarazh")
                if (!directory.exists() && !directory.mkdirs()) return false
                legacyOutputFile = File(directory, displayName)
                true
            }
        } catch (e: Exception) {
            report(false, "Nepavyko sukurti MP3 failo: ${e.message ?: e.javaClass.simpleName}")
            false
        }
    }

    private fun startRecording() {
        try {
            if (!createPublicOutput()) throw IllegalStateException("Nepavyko sukurti MP3 failo")

            val sampleRate = 44100
            val minBufferBytes = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufferBytes <= 0) throw IllegalStateException("Telefonas nepalaiko 44,1 kHz PCM įrašymo")

            val bufferBytes = maxOf(minBufferBytes * 2, 8192)
            val recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferBytes
            )
            if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                recorder.release()
                throw IllegalStateException("Nepavyko paleisti mikrofono")
            }

            val output = if (Build.VERSION.SDK_INT >= 29) {
                val uri = outputUri ?: throw IllegalStateException("Nėra MP3 failo URI")
                val descriptor = contentResolver.openFileDescriptor(uri, "w")
                    ?: throw IllegalStateException("Nepavyko atidaryti MP3 failo")
                ParcelFileDescriptor.AutoCloseOutputStream(descriptor)
            } else {
                java.io.FileOutputStream(legacyOutputFile ?: throw IllegalStateException("Nėra MP3 kelio"))
            }

            // Try conservative LAME configurations in case a device-specific native build
            // rejects the preferred MPEG-1 mono configuration.
            val candidates = listOf(
                Triple(sampleRate, 128, Lame.LameModel.AUTO),
                Triple(sampleRate, 128, Lame.LameModel.MONO),
                Triple(22050, 64, Lame.LameModel.AUTO),
                Triple(16000, 48, Lame.LameModel.AUTO),
                Triple(8000, 32, Lame.LameModel.AUTO)
            )
            var lame: Lame? = null
            val initErrors = mutableListOf<String>()
            for ((outputRate, bitrate, mode) in candidates) {
                try {
                    lame = Lame(sampleRate, 1, outputRate, bitrate, mode, Lame.LameQuality.OK)
                    break
                } catch (e: Exception) {
                    initErrors += "${outputRate}Hz/${bitrate}kbps/mode${mode}: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            val readyLame = lame ?: throw IllegalStateException(
                "MP3 kodavimo variklis nepasileido. Bandymų rezultatai: " + initErrors.joinToString(" | ")
            )
            val encoder = LameOutputStream(readyLame, BufferedOutputStream(output), bufferBytes / 2)

            audioRecord = recorder
            stopRequested = false
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                recorder.release()
                audioRecord = null
                throw IllegalStateException("Android neleido paleisti mikrofono")
            }
            isRecording.set(true)
            report(true, "MP3 įrašymas aktyvus. Failas rašomas į Music/Aliogarazh.")

            recordingThread = Thread({
                val pcmBuffer = ShortArray(bufferBytes / 2)
                var successful = false
                try {
                    while (!stopRequested) {
                        val read = recorder.read(pcmBuffer, 0, pcmBuffer.size)
                        if (read > 0) encoder.write(pcmBuffer, read)
                        else if (read < 0 && !stopRequested) throw IllegalStateException("Mikrofono skaitymo klaida: $read")
                    }
                    successful = true
                } catch (e: Exception) {
                    successful = false
                    report(false, "Įrašymo klaida: ${e.message ?: e.javaClass.simpleName}")
                } finally {
                    try { recorder.stop() } catch (_: Exception) { }
                    recorder.release()
                    audioRecord = null
                    try { encoder.close() } catch (_: Exception) { successful = false }
                    isRecording.set(false)
                    finalizePublicOutput(deleteIncomplete = !successful)
                    if (successful) report(false, "Įrašas išsaugotas aplanke Music/Aliogarazh.")
                    else report(false, "Įrašymas nepavyko; nepilnas MP3 failas pašalintas.")
                    stopSelf()
                }
            }, "Aliogarazh-MP3-encoder").also { it.start() }
        } catch (e: Exception) {
            isRecording.set(false)
            audioRecord?.release()
            audioRecord = null
            finalizePublicOutput(deleteIncomplete = true)
            report(false, "Paleidimo klaida: ${e.message ?: e.javaClass.simpleName}")
            stopSelf()
        }
    }

    private fun finalizePublicOutput(deleteIncomplete: Boolean) {
        outputUri?.let { uri ->
            try {
                if (deleteIncomplete) {
                    contentResolver.delete(uri, null, null)
                } else if (Build.VERSION.SDK_INT >= 29) {
                    val values = ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }
                    contentResolver.update(uri, values, null, null)
                }
            } catch (_: Exception) { }
        }
        if (deleteIncomplete) {
            try { legacyOutputFile?.delete() } catch (_: Exception) { }
        }
        outputUri = null
        legacyOutputFile = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    override fun onDestroy() {
        stopRequested = true
        try { audioRecord?.stop() } catch (_: Exception) { }
        try { recordingThread?.join(3000) } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
