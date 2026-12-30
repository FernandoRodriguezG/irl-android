package io.github.fernandorodriguezg.patadeperro

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.fernandorodriguezg.patadeperro.streaming.LiveState
import io.github.fernandorodriguezg.patadeperro.streaming.LiveStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Tells Android that the user knows about the stream, so that it may use the camera and the microphone while
 * the app is hidden or the screen is off. The work itself is in the engine. Ends together with the stream.
 */
class StreamService : Service() {
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var updates: Job? = null
    private lateinit var wakeLock: PowerManager.WakeLock

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL, getString(R.string.live_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        // Otherwise the processor sleeps when the screen is off. No time limit, because streams last hours.
        // Released in onDestroy, and by Android if the process dies.
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "$packageName:stream")
    }

    @SuppressLint("InlinedApi", "WakelockTimeout") // ServiceCompat leaves out types that Android 10 does not know.
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            app.engine.stopStream()
        }
        // Android requires this within seconds of every start, even if there is nothing left to do.
        val types = ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        ServiceCompat.startForeground(this, NOTIFICATION, notification(app.engine.live.value), types)
        if (updates == null) {
            wakeLock.acquire()
            updates = scope.launch {
                app.engine.live.collect { state ->
                    if (state.status == LiveStatus.OFF) {
                        stopSelf()
                    } else {
                        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(state))
                    }
                }
            }
        }
        // After a crash there is no stream to go back to.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        if (wakeLock.isHeld) {
            wakeLock.release()
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(state: LiveState): Notification {
        val text = when (state.status) {
            LiveStatus.LIVE -> R.string.live_on
            LiveStatus.CONNECTING -> R.string.live_connecting
            LiveStatus.RECONNECTING -> R.string.live_reconnecting
            LiveStatus.STOPPING, LiveStatus.OFF -> R.string.live_stopping
        }
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this,
            0,
            Intent(this, StreamService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_live)
            .setContentTitle(getString(text))
            .setContentText(getString(R.string.live_notification))
            .setContentIntent(open)
            .addAction(0, getString(R.string.live_stop), stop)
            .setOngoing(true)
            .setUsesChronometer(state.liveSince != null)
            .setShowWhen(state.liveSince != null)
            .setWhen(state.liveSince ?: 0)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val CHANNEL = "stream"
        private const val NOTIFICATION = 1
        private const val ACTION_STOP = "stop"

        fun startIntent(context: Context): Intent = Intent(context, StreamService::class.java)
    }
}
