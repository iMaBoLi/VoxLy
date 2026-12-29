package ir.voxly.app.asr

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ir.voxly.app.R

/**
 * The phone's own sound (videos, music, games). Android 10+ only, and Android asks the user every time it is
 * switched on. Calls, and apps that forbid capture, stay silent.
 */
object InternalAudio {
    val supported = Build.VERSION.SDK_INT >= 29

    var projection by mutableStateOf<MediaProjection?>(null)
        internal set
    internal var enabled by mutableStateOf(false)
    val on: Boolean get() = enabled && projection != null

    fun toggle(context: Context) {
        if (!supported) return
        if (projection != null) {
            enabled = !enabled // the permission is kept, so this is instant
        } else {
            context.startActivity(Intent(context, CaptureActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    @SuppressLint("MissingPermission", "NewApi")
    internal fun open(source: MediaProjection): AudioRecord? = runCatching {
        val capture = AudioPlaybackCaptureConfiguration.Builder(source)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
        val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setSampleRate(SAMPLE_RATE).setChannelMask(AudioFormat.CHANNEL_IN_MONO).build()
        AudioRecord.Builder().setAudioPlaybackCaptureConfig(capture).setAudioFormat(format)
            .setBufferSizeInBytes(SAMPLE_RATE * Float.SIZE_BYTES).build()
            .also { it.startRecording() }
    }.getOrNull()
}

/** Adds the phone's sound to each microphone chunk while [InternalAudio] is on. */
class PlaybackMixer {
    private var source: MediaProjection? = null
    private var tap: AudioRecord? = null
    private val heard = FloatArray(SAMPLE_RATE / 20)

    fun mix(mic: FloatArray) {
        val now = InternalAudio.projection.takeIf { InternalAudio.on }
        if (now !== source) {
            release()
            source = now
            tap = now?.let(InternalAudio::open)
        }
        val read = tap?.read(heard, 0, minOf(mic.size, heard.size), AudioRecord.READ_NON_BLOCKING) ?: return
        if ((0 until read).none { heard[it] > 0.002f || heard[it] < -0.002f }) return
        // The speaker also reaches the microphone, so the microphone is lowered while the phone plays.
        for (i in mic.indices) mic[i] = (mic[i] * 0.5f + if (i < read) heard[i] else 0f).coerceIn(-1f, 1f)
    }

    fun release() {
        tap?.release()
        tap = null
    }
}

/** A see-through screen that only shows Android's "start capturing?" question. */
class CaptureActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Open VoxLy and allow the microphone first", Toast.LENGTH_LONG).show()
            return finish()
        }
        if (savedInstanceState == null) {
            @Suppress("DEPRECATION")
            startActivityForResult(getSystemService(MediaProjectionManager::class.java).createScreenCaptureIntent(), 1)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (resultCode == RESULT_OK && data != null) {
            startForegroundService(Intent(this, CaptureService::class.java).putExtra("data", data))
        }
        finish()
    }
}

/** Android only allows capture while a service with a visible notification is running. */
@SuppressLint("NewApi")
class CaptureService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        @Suppress("DEPRECATION")
        val data = intent?.getParcelableExtra<Intent>("data")
        if (data == null) { // "Stop capture" in the notification
            stopSelf()
            return START_NOT_STICKY
        }
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel("sound", "Phone sound", NotificationManager.IMPORTANCE_LOW))
        val off = PendingIntent.getService(this, 0, Intent(this, CaptureService::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, "sound")
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle("Phone sound is available to VoxLy")
            .addAction(Notification.Action.Builder(null, "Stop capture", off).build())
            .build()
        startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        val granted = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, data)
        if (granted == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        granted.registerCallback(
            object : MediaProjection.Callback() {
                override fun onStop() {
                    InternalAudio.projection = null
                    stopSelf()
                }
            },
            Handler(Looper.getMainLooper()),
        )
        InternalAudio.projection = granted
        InternalAudio.enabled = true
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        InternalAudio.projection?.stop()
        InternalAudio.projection = null
        super.onDestroy()
    }
}
