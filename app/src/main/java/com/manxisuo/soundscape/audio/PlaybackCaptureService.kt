package com.manxisuo.soundscape.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.os.Process
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import com.manxisuo.soundscape.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.max

class PlaybackCaptureService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var projection: MediaProjection? = null
    private var recorder: AudioRecord? = null
    private var readerJob: Job? = null
    @Volatile private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCapture()
            stopSelf()
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY

        if (intent?.action == ACTION_START_MICROPHONE) {
            startForegroundForMicrophone()
            startMicrophoneReader()
            return START_NOT_STICKY
        }

        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, 0) ?: 0
        val data = if (Build.VERSION.SDK_INT >= 33) {
            intent?.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION") intent?.getParcelableExtra(EXTRA_RESULT_DATA)
        }
        if (code == 0 || data == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(code, data).also { mediaProjection ->
            mediaProjection.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    stopCapture()
                    stopSelf()
                }
            }, null)
        }
        startReader()
        return START_NOT_STICKY
    }

    private fun startReader() {
        val mediaProjection = projection ?: return
        val sampleRate = 44_100
        val channelMask = AudioFormat.CHANNEL_IN_STEREO
        val minSize = AudioRecord.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
        if (minSize <= 0) {
            stopSelf()
            return
        }
        val config = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .build()
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(channelMask)
            .build()
        val audioRecord = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(max(minSize * 2, sampleRate / 2))
            .setAudioPlaybackCaptureConfig(config)
            .build()
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            stopSelf()
            return
        }
        startReading(audioRecord, sampleRate)
    }

    private fun startForegroundForMicrophone() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }
    }

    private fun startMicrophoneReader() {
        val sampleRate = 44_100
        val channelMask = AudioFormat.CHANNEL_IN_MONO
        val minSize = AudioRecord.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)
        if (minSize <= 0) {
            stopSelf()
            return
        }
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(channelMask)
            .build()
        val audioRecord = try {
            AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(format)
                .setBufferSizeInBytes(max(minSize * 2, sampleRate / 2))
                .build()
        } catch (_: SecurityException) {
            stopSelf()
            return
        }
        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            audioRecord.release()
            stopSelf()
            return
        }
        startReading(audioRecord, sampleRate, channelCount = 1)
    }

    private fun startReading(audioRecord: AudioRecord, sampleRate: Int, channelCount: Int = 2) {
        recorder = audioRecord
        running = true
        try {
            audioRecord.startRecording()
        } catch (_: SecurityException) {
            audioRecord.release()
            recorder = null
            running = false
            stopSelf()
            return
        }
        AudioVisualState.begin()
        val samples = ShortArray(2048)
        val analyzer = SpectrumAnalyzer(sampleRate, channelCount)
        readerJob = serviceScope.launch {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            try {
                while (isActive && running) {
                    val read = try {
                        audioRecord.read(samples, 0, samples.size, AudioRecord.READ_BLOCKING)
                    } catch (error: IllegalStateException) {
                        if (error is CancellationException) throw error
                        break
                    }
                    // stop() may unblock read() after the session is already closed.
                    if (!running || !isActive || read <= 0) {
                        if (!running || !isActive) break
                        continue
                    }
                    AudioVisualState.publish(analyzer.analyze(samples, read))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                running = false
                AudioVisualState.stop()
            }
        }
    }

    private fun stopCapture() {
        running = false
        // Disarm before unblocking the reader so a buffer already in read() cannot republish.
        AudioVisualState.stop()
        runCatching { recorder?.stop() }
        val reader = readerJob
        readerJob = null
        if (reader != null) {
            val finished = runBlocking { withTimeoutOrNull(300) { reader.join() } }
            if (finished == null) reader.cancel()
        }
        runCatching { recorder?.release() }
        recorder = null
        val activeProjection = projection
        projection = null
        runCatching { activeProjection?.stop() }
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
    }

    private fun buildNotification(): Notification {
        val channelId = "soundscape_capture"
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(NotificationChannel(channelId, "声音感应", NotificationManager.IMPORTANCE_LOW))
        }
        val stop = PendingIntent.getService(
            this,
            0,
            Intent(this, PlaybackCaptureService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, channelId)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(android.R.drawable.ic_media_pause, getString(R.string.notification_stop), stop)
            .build()
    }

    override fun onDestroy() {
        stopCapture()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.manxisuo.soundscape.START_CAPTURE"
        const val ACTION_START_MICROPHONE = "com.manxisuo.soundscape.START_MICROPHONE"
        const val ACTION_STOP = "com.manxisuo.soundscape.STOP_CAPTURE"
        const val EXTRA_RESULT_CODE = "projection_result_code"
        const val EXTRA_RESULT_DATA = "projection_result_data"
        private const val NOTIFICATION_ID = 2410
    }
}
