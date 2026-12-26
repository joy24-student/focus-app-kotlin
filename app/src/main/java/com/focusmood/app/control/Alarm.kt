package com.focusmood.app.control

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator

object AlarmHelper {
    fun canExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    /** নির্দিষ্ট সময়ে alarm। Exact permission না থাকলে false। */
    fun set(ctx: Context, atMillis: Long, label: String): Boolean {
        if (!canExact(ctx)) return false
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, AlarmReceiver::class.java).putExtra("label", label)
        val pi = PendingIntent.getBroadcast(
            ctx, (atMillis % 100000).toInt(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
        return true
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val label = intent.getStringExtra("label") ?: "Focus Mood alarm"
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(
                "focus_alarm", "Focus Alarm", NotificationManager.IMPORTANCE_HIGH))
        }
        val builder = if (Build.VERSION.SDK_INT >= 26)
            Notification.Builder(ctx, "focus_alarm") else
            @Suppress("DEPRECATION") Notification.Builder(ctx)
        val n = builder
            .setContentTitle("⏰ $label")
            .setContentText("সময় হয়েছে — Focus Mood")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % 100000).toInt(), n)
        try {
            RingtoneManager.getRingtone(
                ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))?.play()
        } catch (e: Exception) { }
        try {
            val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 500, 200, 500), -1))
            } else {
                @Suppress("DEPRECATION") v.vibrate(800)
            }
        } catch (e: Exception) { }
    }
}
