package com.coolapps.digital.alarm.clock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.coolapps.digital.alarm.clock.R
import com.coolapps.digital.alarm.clock.presentation.logD
import com.coolapps.digital.alarm.clock.presentation.navigation.Screen
import com.coolapps.digital.alarm.clock.util.Analytics
import com.coolapps.digital.alarm.clock.util.NotificationChannelType
import com.coolapps.digital.alarm.clock.util.NotificationHandler
import dagger.hilt.android.AndroidEntryPoint
import jakarta.inject.Inject

@AndroidEntryPoint
class ScheduledNotificationReceiver : BroadcastReceiver() {

	@Inject
	lateinit var notificationHandler: NotificationHandler

	@Inject
	lateinit var analytics: Analytics

	override fun onReceive(context: Context, intent: Intent) {
		when (intent.action) {
			ACTION_TRIAL_REMINDER -> handleTrialReminder(context)
		}
	}

	private fun handleTrialReminder(context: Context) {
		val title = context.getString(R.string.trial_reminder_title)
		val message = context.getString(R.string.trial_reminder_message)

		val notification = notificationHandler.build(
			notificationChannel = NotificationChannelType.Engagement,
			notificationTitle = title,
			notificationText = message,
			targetScreen = Screen.AlarmContainer,
		)
		notificationHandler.show(notification)
		logD("in ScheduledNotificationReceiver (Trial Reminder)")

		analytics.captureEvent(
			"trial_reminder_notification_shown",
			mapOf("source" to "ScheduledNotificationReceiver")
		)
	}

	companion object {
		const val ACTION_TRIAL_REMINDER = "com.coolapps.digital.alarm.clock.ACTION_TRIAL_REMINDER"
	}
}
