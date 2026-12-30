package lt.rs.callrecorder.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MicrophoneRecordingService : Service() {
    private var recorder: MediaRecorder? = null
    private var outputUri: Uri? = null
    private var legacyOutputFile: File? = null
    private var outputDescriptor: ParcelFileDescriptor? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(NotificationChannel("rec", "Įrašymas", NotificationManager.IMPORTANCE_LOW))
        }
        startForeground(
            1,
            NotificationCompat.Builder(this, "rec")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Aliogarazh")
                .setContentText("Vyksta įrašymas į Music/Aliogarazh")
                .setOngoing(true)
                .build()
        )
        startRecording()
    }

    private fun createPublicOutput(): Boolean {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val displayName = "Aliogarazh_$stamp.m4a"
        return try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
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
        } catch (_: Exception) {
            false
        }
    }

    private fun startRecording() {
        try {
            if (!createPublicOutput()) {
                stopSelf()
                return
            }
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(128000)
            r.setAudioSamplingRate(44100)
            if (Build.VERSION.SDK_INT >= 29) {
                val uri = outputUri ?: throw IllegalStateException("Nepavyko sukurti įrašo failo")
                outputDescriptor = contentResolver.openFileDescriptor(uri, "w")
                    ?: throw IllegalStateException("Nepavyko atidaryti įrašo failo")
                r.setOutputFile(outputDescriptor!!.fileDescriptor)
            } else {
                r.setOutputFile(legacyOutputFile?.absolutePath ?: throw IllegalStateException("Nėra įrašo kelio"))
            }
            r.prepare()
            r.start()
            recorder = r
        } catch (_: Exception) {
            finalizePublicOutput(deleteIncomplete = true)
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
        try { outputDescriptor?.close() } catch (_: Exception) { }
        outputDescriptor = null
        outputUri = null
        legacyOutputFile = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    override fun onDestroy() {
        val stopped = try {
            recorder?.stop()
            true
        } catch (_: Exception) {
            false
        }
        recorder?.release()
        recorder = null
        finalizePublicOutput(deleteIncomplete = !stopped)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
