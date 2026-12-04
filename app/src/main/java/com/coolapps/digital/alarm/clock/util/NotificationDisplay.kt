package com.coolapps.digital.alarm.clock.util

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.coolapps.digital.alarm.clock.R
import com.coolapps.digital.alarm.clock.presentation.MainActivity
import com.coolapps.digital.alarm.clock.presentation.navigation.Screen
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlin.random.Random

enum class NotificationChannelType(
    val channelId: String,
    val channelName: String,
    val importance: Int,
    val description: String,
) {
    AlarmNotification(
        channelId = "alarm_channel",
        channelName = "Alarms",
        importance = NotificationManager.IMPORTANCE_HIGH,
        description = "Alarm notification channel",
    ),
    ErrorChannel(
        channelId = "reminder_channel",
        channelName = "Reminders",
        importance = NotificationManager.IMPORTANCE_HIGH,
        description = "Alarm error channel",
    ),
    GeneralNotification(
        channelId = "general_channel",
        channelName = "General",
        importance = NotificationManager.IMPORTANCE_DEFAULT,
        description = "General app notification channel",
    ),
    PushNotification(
        channelId = "push_notification",
        channelName = "Updates & Reminders",
        importance = NotificationManager.IMPORTANCE_DEFAULT,
        description = "Updates and re-engagement reminders from the app",
    ),
    Engagement(
        channelId = "engagement_channel",
        channelName = "Reminders",
        importance = NotificationManager.IMPORTANCE_DEFAULT,
        description = "Re-engagement reminders when you haven't used alarms recently",
    ),
}

class NotificationHandler @Inject constructor(@ApplicationContext val context: Context) {

    private val notificationManager: NotificationManager =
        checkNotNull(context.getSystemService(NotificationManager::class.java))

    fun build(
        notificationChannel: NotificationChannelType,
        notificationTitle: String,
        notificationText: String,
        targetScreen: Screen = Screen.AlarmContainer,
        extras: Map<String, String> = emptyMap(),
    ): Notification {
        val deepLinkUri = getDeepLinkUriForScreen(targetScreen)
        val contentIntent = createPendingIntent(deepLinkUri, extras)
        val largeIconBitmap = BitmapFactory.decodeResource(context.resources, R.mipmap.app_icon)

        return NotificationCompat.Builder(context, notificationChannel.channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setLargeIcon(largeIconBitmap)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(notificationTitle)
            .setContentText(notificationText)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
    }

    private fun getDeepLinkUriForScreen(screen: Screen): Uri = when (screen) {
        is Screen.AlarmContainer -> "alarmapp://home".toUri()
        is Screen.SettingsScreen -> "alarmapp://settings".toUri()
        is Screen.AlarmEditRoute, is Screen.AlarmCreateRoute -> "alarmapp://create".toUri()
        is Screen.OnboardingScreen, is Screen.OnboardingScreen2, is Screen.OnboardingScreen3 ->
            "alarmapp://onboarding".toUri()
        is Screen.Paywall -> "alarmapp://paywall".toUri()
        is Screen.CustomerCenter -> "alarmapp://customercenter".toUri()
    }

    private fun createPendingIntent(
        uri: Uri,
        extras: Map<String, String>,
    ): PendingIntent {
        val intent = Intent(Intent.ACTION_VIEW, uri, context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            extras.forEach { (key, value) -> putExtra(key, value) }
        }
        val requestCode = extras[EXTRA_GOOGLE_MESSAGE_ID]?.hashCode()
            ?: if (extras.isNotEmpty()) Random.nextInt(1, MAX_NOTIFICATION_ID) else uri.hashCode()

        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createNotificationChannel(notificationChannelDetail: NotificationChannelType) {
        val channel = NotificationChannel(
            notificationChannelDetail.channelId,
            notificationChannelDetail.channelName,
            notificationChannelDetail.importance,
        ).apply {
            description = notificationChannelDetail.description
        }
        notificationManager.createNotificationChannel(channel)
    }

    fun createNotificationChannels() {
        NotificationChannelType.entries.forEach {
            createNotificationChannel(it)
        }
    }

    fun show(notification: Notification) {
        notificationManager.notify(Random.nextInt(1, MAX_NOTIFICATION_ID), notification)
    }

    companion object {
        const val EXTRA_GOOGLE_MESSAGE_ID = "google.message_id"
        private const val MAX_NOTIFICATION_ID = 100_000_000
    }
}
