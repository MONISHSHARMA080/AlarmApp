package com.coolapps.digital.alarm.clock.util

enum class OnboardingReviewTrigger(val flagValue: Int) {
	OFF(0),
	AFTER_WAKE_UP_TIME(1),
	AFTER_ALARM_SET(2),
	AFTER_ONBOARDING(3);

	companion object {
		fun fromFlagValue(value: Int?): OnboardingReviewTrigger =
			entries.firstOrNull { it.flagValue == value } ?: OFF
	}
}

data class FeatureFlagsData(
		val minDaysSinceInstall: Int = 7,
		val minAlarmsCreated: Int = 3,
		val cooldownDays: Int = 8,
		val inAppReviewEnabled: Boolean = true,
		val onboardingReviewTrigger: OnboardingReviewTrigger = OnboardingReviewTrigger.OFF,
		val feedbackPromptConfig: FeedbackPromptConfig = FeedbackPromptConfig(),
		val isHardPaywallEnabled: Boolean = false,
		val isWeeklyRepeatPremium: Boolean = true,
		val isSnoozePremium: Boolean = false,
		val isSoundPickerPremium: Boolean = true,
		val isCustomAlarmVolumePremium: Boolean = false,
)

data class FeedbackPromptConfig(
		val enabled: Boolean = true,
		val startDay: Int = 2,
		val cooldownDays: Int = 14,
)

data class EngagementConfig(
		val enabled: Boolean,
		val inactiveDays: Long,
		val checkIntervalHours: Long,
		val notificationTimeSlot: OfflineNotificationTimeSlot
) {
	override fun toString(): String {
		return "EngagementConfig(enabled=$enabled, inactiveDays=$inactiveDays, checkIntervalHours=$checkIntervalHours, notificationTimeSlot=$notificationTimeSlot)"
	}
}
