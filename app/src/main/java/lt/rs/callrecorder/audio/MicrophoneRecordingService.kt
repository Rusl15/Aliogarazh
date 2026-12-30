package lt.rs.callrecorder.audio

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MicrophoneRecordingService : Service() {
    private var recorder: MediaRecorder? = null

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
                .setContentText("Vyksta mikrofono įrašymas")
                .setOngoing(true)
                .build()
        )
        startRecording()
    }

    private fun startRecording() {
        try {
            // Internal app storage: other ordinary apps cannot browse this directory.
            // No cloud upload or network permission is used by this prototype.
            val dir = File(filesDir, "recordings").apply { mkdirs() }
            val name = "Aliogarazh_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".m4a"
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(128000)
            r.setAudioSamplingRate(44100)
            r.setOutputFile(File(dir, name).absolutePath)
            r.prepare()
            r.start()
            recorder = r
        } catch (_: Exception) {
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    override fun onDestroy() {
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
