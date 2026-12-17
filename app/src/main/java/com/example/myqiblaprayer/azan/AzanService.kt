package com.example.myqiblaprayer.azan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.myqiblaprayer.MainActivity
import com.example.myqiblaprayer.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AzanService : Service() {
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(serviceJob + Dispatchers.Main.immediate)

    private var player: MediaPlayer? = null
    private var session: MediaSession? = null
    private var vibrator: Vibrator? = null
    private var prayerName: String = "Prayer"
    private var mode: Int = AudioManager.RINGER_MODE_SILENT
    private var minimised = false
    private var foregroundStarted = false
    private var finished = false

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                finished = false
                if (!foregroundStarted) {
                    prayerName = intent.getStringExtra(AzanScheduler.EXTRA_PRAYER) ?: prayerName
                    mode = ringerMode()
                    ensureChannels()
                    enterForeground(buildNotification())
                }
                finishAzan()
            }
            ACTION_MINIMISE -> {
                if (!foregroundStarted) {
                    begin(intent)
                } else {
                    minimised = true
                    getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
                    enterForeground(buildNotification())
                }
            }
            else -> begin(intent)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        detachPlayback()?.let(::releasePlaybackOffMain)
        serviceJob.cancel()
        super.onDestroy()
    }

    override fun onTimeout(startId: Int) {
        stopOnTimeout(startId)
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopOnTimeout(startId)
    }

    /**
     * ActivityManager gives a short-service a few seconds after
     * [onTimeout] to leave the foreground. Missing that window is the
     * "FOREGROUND_SERVICE_TYPE_SHORT_SERVICE did not stop within a timeout" ANR.
     */
    private fun stopOnTimeout(startId: Int) {
        if (!finished) finishAzan()
        stopSelf(startId)
    }

    private fun begin(intent: Intent?) {
        finished = false
        minimised = false
        prayerName = intent?.getStringExtra(AzanScheduler.EXTRA_PRAYER)?.ifBlank { "Prayer" } ?: "Prayer"
        mode = ringerMode()
        ensureChannels()
        val previous = detachPlayback()
        enterForeground(buildNotification())
        previous?.let(::releasePlaybackOffMain)
        when (mode) {
            AudioManager.RINGER_MODE_NORMAL -> {
                vibrate()
                startAzan()
            }
            AudioManager.RINGER_MODE_VIBRATE -> {
                vibrate()
                retireShortService()
            }
            else -> retireShortService()
        }
    }

    private fun ringerMode(): Int {
        val audio = getSystemService(AudioManager::class.java) ?: return AudioManager.RINGER_MODE_SILENT
        return audio.ringerMode
    }

    private fun startAzan() {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val resId = if (prayerName.equals("Subuh", ignoreCase = true)) R.raw.azan_subuh else R.raw.azan_regular
        session = MediaSession(this, "azan").apply {
            setPlaybackState(
                PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_STOP)
                    .setState(PlaybackState.STATE_PLAYING, 0L, 1f)
                    .build(),
            )
            isActive = true
        }
        val fd = resources.openRawResourceFd(resId) ?: run {
            finishAzan()
            return
        }
        val player = MediaPlayer()
        this.player = player
        try {
            player.setAudioAttributes(attributes)
            player.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)
            player.setOnPreparedListener { prepared ->
                if (!finished) prepared.start()
            }
            player.setOnCompletionListener { finishAzan() }
            player.setOnErrorListener { _, _, _ ->
                finishAzan()
                true
            }
            player.prepareAsync()
        } catch (_: Exception) {
            finishAzan()
        } finally {
            fd.close()
        }
    }

    private fun vibrate() {
        val effect = VibrationEffect.createOneShot(3_000L, VibrationEffect.DEFAULT_AMPLITUDE)
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        }
        this.vibrator = vibrator
        vibrator.vibrate(effect)
    }

    private fun finishAzan() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            finishAzanOnMain()
        } else {
            serviceScope.launch(Dispatchers.Main.immediate) { finishAzanOnMain() }
        }
    }

    private fun finishAzanOnMain() {
        if (finished) return
        finished = true
        val playback = detachPlayback()
        if (foregroundStarted) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            foregroundStarted = false
        }
        getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        stopSelf()
        playback?.let(::releasePlaybackOffMain)
        scheduleNextOffMain()
    }

    /**
     * Silent and vibrate alerts do not play audio, so the only legal foreground
     * type is shortService, which ANRs if it is still foreground after about
     * three minutes. Post the banner, then leave the foreground in this same
     * start command. The one-shot vibration is left running.
     */
    private fun retireShortService() {
        if (finished) return
        finished = true
        vibrator = null
        if (foregroundStarted) {
            stopForeground(STOP_FOREGROUND_DETACH)
            foregroundStarted = false
        }
        stopSelf()
        scheduleNextOffMain()
    }

    private fun detachPlayback(): PlaybackHandles? {
        val player = this.player
        val session = this.session
        val vibrator = this.vibrator
        this.player = null
        this.session = null
        this.vibrator = null
        if (player == null && session == null && vibrator == null) return null
        player?.setOnCompletionListener(null)
        player?.setOnErrorListener(null)
        player?.setOnPreparedListener(null)
        return PlaybackHandles(player, session, vibrator)
    }

    /**
     * stop/reset/release run on [Dispatchers.IO]. [NonCancellable] is the parent
     * job so [onDestroy] can cancel [serviceJob] without aborting teardown or
     * running it on the main thread (where it ANRs, and deadlocks inside
     * MediaPlayer's completion callback).
     */
    private fun releasePlaybackOffMain(playback: PlaybackHandles) {
        offMain {
            playback.vibrator?.let { vibrator -> runCatching { vibrator.cancel() } }
            playback.player?.let { player ->
                runCatching { player.stop() }
                runCatching { player.reset() }
                runCatching { player.release() }
            }
            playback.session?.let { session ->
                runCatching { session.isActive = false }
                runCatching { session.release() }
            }
        }
    }

    private fun scheduleNextOffMain() {
        val app = applicationContext
        offMain {
            runCatching { AzanScheduler.scheduleNext(app) }
        }
    }

    private fun offMain(block: suspend () -> Unit) {
        serviceScope.launch(Dispatchers.IO + NonCancellable) {
            block()
        }
    }

    private fun enterForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val type = if (mode == AudioManager.RINGER_MODE_NORMAL) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            }
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundStarted = true
    }

    private fun buildNotification(): Notification {
        val title = "Time for $prayerName"
        val channel = when {
            minimised -> CHANNEL_ONGOING
            mode == AudioManager.RINGER_MODE_NORMAL -> CHANNEL_SOUND
            mode == AudioManager.RINGER_MODE_VIBRATE -> CHANNEL_VIBRATE
            else -> CHANNEL_SILENT
        }
        val builder = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_stat_azan)
            .setContentTitle(title)
            .setColor(android.graphics.Color.parseColor("#E0C17A"))
            .setOngoing(true)
            .setAutoCancel(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openApp())
        when (mode) {
            AudioManager.RINGER_MODE_NORMAL -> {
                if (minimised) {
                    builder
                        .setSilent(true)
                        .setOnlyAlertOnce(true)
                        .setPriority(NotificationCompat.PRIORITY_LOW)
                        .addAction(0, "Stop Azan", serviceAction(ACTION_DISMISS))
                        .addAction(0, "Dismiss", serviceAction(ACTION_DISMISS))
                } else {
                    builder
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setCategory(NotificationCompat.CATEGORY_ALARM)
                        .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                        .addAction(0, "Minimise", serviceAction(ACTION_MINIMISE))
                        .addAction(0, "Dismiss", serviceAction(ACTION_DISMISS))
                }
            }
            AudioManager.RINGER_MODE_VIBRATE -> {
                builder
                    .setSilent(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .addAction(0, "Dismiss", serviceAction(ACTION_DISMISS))
            }
            else -> {
                builder
                    .setSilent(true)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .addAction(0, "Dismiss", serviceAction(ACTION_DISMISS))
            }
        }
        return builder.build()
    }

    private fun serviceAction(action: String): PendingIntent {
        val intent = Intent(this, AzanService::class.java).setAction(action)
        return PendingIntent.getService(
            this,
            action.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openApp(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
        return PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun ensureChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        val sound = NotificationChannel(CHANNEL_SOUND, "Azan", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Prayer time azan"
            setSound(null, null)
            enableVibration(false)
        }
        val vibrate = NotificationChannel(CHANNEL_VIBRATE, "Azan vibrate", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Prayer time alert without sound"
            setSound(null, null)
            enableVibration(false)
        }
        val silent = NotificationChannel(CHANNEL_SILENT, "Azan silent", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Silent prayer time alert"
            setSound(null, null)
            enableVibration(false)
        }
        val ongoing = NotificationChannel(CHANNEL_ONGOING, "Azan playing", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Azan continues while the banner is minimised"
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(sound)
        manager.createNotificationChannel(vibrate)
        manager.createNotificationChannel(silent)
        manager.createNotificationChannel(ongoing)
    }

    companion object {
        private const val NOTIFICATION_ID = 704
        private const val CHANNEL_SOUND = "azan_sound"
        private const val CHANNEL_VIBRATE = "azan_vibrate"
        private const val CHANNEL_SILENT = "azan_silent"
        private const val CHANNEL_ONGOING = "azan_ongoing"
        private const val ACTION_DISMISS = "com.example.myqiblaprayer.AZAN_DISMISS"
        private const val ACTION_MINIMISE = "com.example.myqiblaprayer.AZAN_MINIMISE"

        fun start(context: Context, prayerName: String) {
            val intent = Intent(context, AzanService::class.java).apply {
                action = ACTION_START
                putExtra(AzanScheduler.EXTRA_PRAYER, prayerName)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        private const val ACTION_START = "com.example.myqiblaprayer.AZAN_START"
    }
}

private class PlaybackHandles(
    val player: MediaPlayer?,
    val session: MediaSession?,
    val vibrator: Vibrator?,
)
