package com.j1it.app.sync

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.j1it.app.MainActivity
import com.j1it.app.R
import java.util.Calendar

object ReminderScheduler {
  private const val CHANNEL_ID = "j1it_meal_reminders"
  private const val REQ_LUNCH = 2001
  private const val REQ_DINNER = 2002

  fun hasNotificationPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
      ) == PackageManager.PERMISSION_GRANTED
    } else {
      true
    }
  }

  fun scheduleDailyReminders(context: Context) {
    ensureChannel(context)
    scheduleSlot(context, REQ_LUNCH, hour = 11, minute = 30, title = "Tới giờ ăn trưa rồi! 🍜", body = "Quay vòng J1IT để chọn quán ngon gần bạn ngay.")
    scheduleSlot(context, REQ_DINNER, hour = 18, minute = 0, title = "Tối nay ăn & chơi gì? 🎡", body = "Thử Combo 3 món hoặc quay vòng may mắn cùng J1IT!")
  }

  fun cancelReminders(context: Context) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    listOf(REQ_LUNCH, REQ_DINNER).forEach { reqCode ->
      val intent = Intent(context, MealReminderReceiver::class.java)
      val pending = PendingIntent.getBroadcast(
        context,
        reqCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      alarmManager.cancel(pending)
    }
  }

  private fun scheduleSlot(
    context: Context,
    requestCode: Int,
    hour: Int,
    minute: Int,
    title: String,
    body: String,
  ) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent = Intent(context, MealReminderReceiver::class.java).apply {
      putExtra("title", title)
      putExtra("body", body)
      putExtra("notif_id", requestCode)
    }
    val pending = PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val cal = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, hour)
      set(Calendar.MINUTE, minute)
      set(Calendar.SECOND, 0)
      if (timeInMillis <= System.currentTimeMillis()) {
        add(Calendar.DAY_OF_YEAR, 1)
      }
    }

    alarmManager.setInexactRepeating(
      AlarmManager.RTC_WAKEUP,
      cal.timeInMillis,
      AlarmManager.INTERVAL_DAY,
      pending,
    )
  }

  fun ensureChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      if (manager.getNotificationChannel(CHANNEL_ID) == null) {
        val channel = NotificationChannel(
          CHANNEL_ID,
          "Nhắc giờ ăn & đi chơi J1IT",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Nhắc nhở chọn quán lúc 11:30 và 18:00 mỗi ngày"
        }
        manager.createNotificationChannel(channel)
      }
    }
  }
}

class MealReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (!AuthPrefs.isReminderEnabled(context)) return
    if (!ReminderScheduler.hasNotificationPermission(context)) return
    ReminderScheduler.ensureChannel(context)

    val title = intent.getStringExtra("title") ?: "J1IT nhắc bạn!"
    val body = intent.getStringExtra("body") ?: "Quay vòng may mắn để chọn địa điểm ngay!"
    val notifId = intent.getIntExtra("notif_id", 2001)

    val launchIntent = Intent(context, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val contentIntent = PendingIntent.getActivity(
      context,
      notifId,
      launchIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val notification = NotificationCompat.Builder(context, "j1it_meal_reminders")
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(body)
      .setAutoCancel(true)
      .setContentIntent(contentIntent)
      .build()

    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
    manager.notify(notifId, notification)
  }
}
