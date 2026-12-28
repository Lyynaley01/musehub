package com.rizz.musehub

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object Notifier {
    const val CH_DONE = "chat_done"
    const val CH_WATCH = "watch_status"

    fun channels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_DONE, "chat selesai", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                description = "muse selesai jawab di chat yang dipantau"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_WATCH, "status pemantauan", NotificationManager.IMPORTANCE_LOW)
        )
    }

    @SuppressLint("MissingPermission")
    fun done(ctx: Context, accountId: String, url: String, title: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val open = Intent(ctx, MainActivity::class.java).apply {
            putExtra("acc", accountId)
            putExtra("url", url)
        }
        val id = (accountId + url).hashCode()
        val pi = PendingIntent.getActivity(
            ctx, id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CH_DONE)
            .setSmallIcon(R.drawable.ic_chat)
            .setContentTitle("muse selesai")
            .setContentText((title.ifBlank { "chat" }) + " sudah dijawab")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }
}
