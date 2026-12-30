package io.github.peixotorms.appdiet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Does no work itself: while it runs, Android lets [FoodAnalyzer] finish with the app in the background. */
class AnalysisService : Service() {
    private val scope = MainScope()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            ServiceCompat.startForeground(this, 1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE)
        } catch (_: IllegalStateException) {
            // The app already left the foreground. The analysis goes on without protection.
            stopSelf()
            return START_NOT_STICKY
        }
        scope.launch {
            (application as App).analyzer.state.first { it !is Analysis.Running }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    /** Android allows about three minutes. After that the analysis goes on without protection. */
    override fun onTimeout(startId: Int) = stopSelf()

    override fun onDestroy() = scope.cancel()

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, "Reading food", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_nav_nutrition)
            .setContentTitle("Reading your food")
            .setContentIntent(open)
            .setProgress(0, 0, true)
            .setOngoing(true)
            .build()
    }

    private companion object {
        const val CHANNEL = "analysis"
    }
}
