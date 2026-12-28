package com.rizz.musehub

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

// foreground service cuma buat jagain proses tetap hidup selama ada chat yang dipantau
class WatchService : Service() {

    override fun onCreate() {
        super.onCreate()
        Notifier.channels(this)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val count = WatchStore.all(this).size
        val n = NotificationCompat.Builder(this, Notifier.CH_WATCH)
            .setSmallIcon(R.drawable.ic_chat)
            .setContentTitle("muse hub memantau")
            .setContentText("$count chat dipantau")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(STATUS_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(STATUS_ID, n)
        }

        if (count == 0) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    companion object {
        private const val STATUS_ID = 1

        fun sync(ctx: Context) {
            val i = Intent(ctx, WatchService::class.java)
            if (WatchStore.all(ctx).isEmpty()) {
                ctx.stopService(i)
            } else {
                ContextCompat.startForegroundService(ctx, i)
            }
        }
    }
}
