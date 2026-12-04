package com.coolapps.digital.alarm.clock.receiver

import android.annotation.SuppressLint
import com.coolapps.digital.alarm.clock.util.Analytics
import com.coolapps.digital.alarm.clock.util.NotificationChannelType
import com.coolapps.digital.alarm.clock.util.NotificationHandler
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import jakarta.inject.Inject

@SuppressLint("MissingFirebaseInstanceTokenRefresh")
@AndroidEntryPoint
class FirebaseMessagingService : FirebaseMessagingService() {
    @Inject
    lateinit var analytics: Analytics

    @Inject
    lateinit var notificationHandler: NotificationHandler

    override fun onRegistered(firebaseID: String) {
        super.onRegistered(firebaseID)
        analytics.setFcmToken(firebaseID)
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        if (!analytics.isPushNotificationsEnabled()) return

        val title = remoteMessage.notification?.title
            ?: remoteMessage.data["title"]
            ?: return

        val message = remoteMessage.notification?.body
            ?: remoteMessage.data["body"]
            ?: remoteMessage.data["message"]
            ?: return

        showNotification(title, message, remoteMessage)
        analytics.captureEvent(
            "fcm_message_received",
            buildMap {
                put("title", title)
                put("message", message)
                remoteMessage.messageId?.let { put("message_id", it) }
            },
        )
    }

    private fun showNotification(
        title: String,
        message: String,
        remoteMessage: RemoteMessage,
    ) {
        val extras = buildMap {
            putAll(remoteMessage.data)
            remoteMessage.messageId?.let { put(NotificationHandler.EXTRA_GOOGLE_MESSAGE_ID, it) }
        }
        val notification = notificationHandler.build(
            notificationChannel = NotificationChannelType.PushNotification,
            notificationTitle = title,
            notificationText = message,
            extras = extras,
        )
        notificationHandler.show(notification)
    }
}
