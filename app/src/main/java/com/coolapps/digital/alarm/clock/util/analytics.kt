package com.coolapps.digital.alarm.clock.util

import android.content.Context
import android.os.Build
import androidx.core.content.edit
import com.coolapps.digital.alarm.clock.BuildConfig
import com.coolapps.digital.alarm.clock.presentation.logD
import com.google.android.gms.appset.AppSet
import com.google.android.gms.appset.AppSetIdInfo
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.posthog.PersonProfiles
import com.posthog.PostHog
import com.posthog.PostHogOnFeatureFlags
import com.posthog.android.PostHogAndroid
import com.posthog.android.PostHogAndroidConfig
import com.posthog.logs.PostHogLogSeverity
import com.revenuecat.purchases.Purchases
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

object FeatureFlagKeys {
	const val IN_APP_REVIEW_ENABLED = "in_app_review_enabled"
	const val ONBOARDING_IN_APP_REVIEW_TRIGGER = "onboarding_in_app_review_trigger"
	const val HARD_PAYWALL_ENABLED = "hard_paywall_enabled"
	const val MIN_ALARMS_CREATED = "min_alarms_created"
	const val COOLDOWN_DAYS = "cooldown_days"
	const val MIN_DAYS_SINCE_INSTALL = "min_days_since_install"
	const val IN_APP_FEEDBACK_ENABLED = "feedback_enabled"
	const val IN_APP_FEEDBACK_START_DAY = "feedback_start_day"
	const val IN_APP_FEEDBACK_COOLDOWN_DAYS = "feedback_cooldown_days"

	const val WEEKLY_REPEAT_PREMIUM_ENABLED = "weekly_repeat_premium_enabled"
	const val SNOOZE_PREMIUM_ENABLED = "snooze_premium_enabled"
	const val SOUND_PICKER_PREMIUM_ENABLED = "sound_picker_premium_enabled"
	const val ALARM_VOLUME_PREMIUM_ENABLED = "alarm_volume_premium_enabled"
}


class Analytics(
		val context: Context,
	){
	private var isFeatureFlagsLoaded = false
	private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
	companion object {
		const val POSTHOG_HOST = "https://us.i.posthog.com"
		private const val PREFS_NAME = "alarm_app_prefs"
		private const val KEY_PUSH_NOTIFICATIONS_ENABLED = "push_notifications_enabled"

		fun isRunningOnEmulator(): Boolean {
			return (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"))
					|| Build.FINGERPRINT.startsWith("generic")
					|| Build.FINGERPRINT.startsWith("unknown")
					|| Build.HARDWARE.contains("goldfish")
					|| Build.HARDWARE.contains("ranchu")
					|| Build.MODEL.contains("google_sdk")
					|| Build.MODEL.contains("Emulator")
					|| Build.MODEL.contains("Android SDK built for x86")
					|| Build.MANUFACTURER.contains("Genymotion")
					|| Build.PRODUCT.contains("sdk_google")
					|| Build.PRODUCT.contains("google_sdk")
					|| Build.PRODUCT.contains("sdk")
					|| Build.PRODUCT.contains("sdk_x86")
					|| Build.PRODUCT.contains("sdk_gphone")
					|| Build.PRODUCT.contains("vbox86p")
					|| Build.PRODUCT.contains("emulator")
					|| Build.PRODUCT.contains("simulator")
		}
	}

	val isEnabled: Boolean = !BuildConfig.DEBUG &&
			!BuildConfig.SKIP_POSTHOG &&
			BuildConfig.POSTHOG_API_KEY.isNotBlank() &&
			!isRunningOnEmulator()

	private val _featureFlagsData  = MutableStateFlow<FeatureFlagsData?>(null)
	// null means not loaded
	val featureFlagsData: StateFlow<FeatureFlagsData?> = _featureFlagsData.asStateFlow()

	var config: PostHogAndroidConfig? = null
	val coroutineScope = CoroutineScope(Dispatchers.IO)

	init {
		logD("Analytics isEnabled=$isEnabled (debug=${BuildConfig.DEBUG}, skipPostHog=${BuildConfig.SKIP_POSTHOG}, keyPresent=${BuildConfig.POSTHOG_API_KEY.isNotBlank()}, emulator=${isRunningOnEmulator()})")
		if (isEnabled) {
			val postHogConfig = PostHogAndroidConfig(
				projectToken = BuildConfig.POSTHOG_API_KEY,
				host = POSTHOG_HOST,
			).apply {
				captureScreenViews = true
				capturePushNotificationSubscriptions = isPushNotificationsEnabled()
				personProfiles = PersonProfiles.ALWAYS
				errorTrackingConfig.autoCapture = true
				sessionReplayConfig.maskAllTextInputs = false
				sessionReplayConfig.maskAllImages = false
				sessionReplayConfig.captureLogcat = true
				sessionReplay = true
				sessionReplayConfig.screenshot = true
				onFeatureFlags = PostHogOnFeatureFlags {
					isFeatureFlagsLoaded = true
					coroutineScope.launch {
						loadFeatureFlagsFromPostHog()
					}
				}
			}
			PostHogAndroid.setup(context, postHogConfig)
			PostHog.optIn()
			config = postHogConfig
			coroutineScope.launch {
				identifyAnonymousUser()
			}
		} else {
			// Provide fallback default feature flags so app doesn't hang in debug / emulator
			_featureFlagsData.value = FeatureFlagsData(
				inAppReviewEnabled = false,
				minAlarmsCreated = 3,
				cooldownDays = 7,
				minDaysSinceInstall = 3,
				feedbackPromptConfig = FeedbackPromptConfig(
					startDay = 0,
					cooldownDays = 0
				),
				isHardPaywallEnabled = false,
			)
		}
	}

	private fun getIntFeatureFlag(key: String): Int? {
		if (!isEnabled) return null
		val value = PostHog.getFeatureFlagResult(key, sendFeatureFlagEvent = isEnabled) ?: return null
		return when (val payload = value.payload) {
			is Number -> payload.toInt()   // remote config numbers come back as Double from JSON
			is String -> payload.toIntOrNull()
			else -> if (value.enabled) value.variant?.toIntOrNull() else null
		}
	}


	private fun loadFeatureFlagsFromPostHog() {
		if (!isEnabled) return
		val enabled = PostHog.isFeatureEnabled(FeatureFlagKeys.IN_APP_REVIEW_ENABLED, defaultValue = true)
		val isHardPaywall = PostHog.isFeatureEnabled(FeatureFlagKeys.HARD_PAYWALL_ENABLED, defaultValue = false)
		val minAlarms = getIntFeatureFlag(FeatureFlagKeys.MIN_ALARMS_CREATED)
		val cooldownDays = getIntFeatureFlag(FeatureFlagKeys.COOLDOWN_DAYS)
		val minDaysSinceInstall = getIntFeatureFlag(FeatureFlagKeys.MIN_DAYS_SINCE_INSTALL)
		val feedbackEnabled = PostHog.isFeatureEnabled(FeatureFlagKeys.IN_APP_FEEDBACK_ENABLED, defaultValue = false)
		val feedbackStartDay = getIntFeatureFlag(FeatureFlagKeys.IN_APP_FEEDBACK_START_DAY)
			?.takeIf { it >= 0 } ?: 7
		val feedbackCooldownDays = getIntFeatureFlag(FeatureFlagKeys.IN_APP_FEEDBACK_COOLDOWN_DAYS)
			?.takeIf { it > 0 } ?: 14
		val isWeeklyRepeatPremium = PostHog.isFeatureEnabled(FeatureFlagKeys.WEEKLY_REPEAT_PREMIUM_ENABLED, defaultValue = true)
		val isSnoozePremium = PostHog.isFeatureEnabled(FeatureFlagKeys.SNOOZE_PREMIUM_ENABLED, defaultValue = false)
		val isSoundPickerPremium = PostHog.isFeatureEnabled(FeatureFlagKeys.SOUND_PICKER_PREMIUM_ENABLED, defaultValue = false)
		val isCustomAlarmVolumePremium = PostHog.isFeatureEnabled(FeatureFlagKeys.ALARM_VOLUME_PREMIUM_ENABLED, defaultValue = false)
		val onboardingReviewTrigger = when (getIntFeatureFlag(FeatureFlagKeys.ONBOARDING_IN_APP_REVIEW_TRIGGER)) {
			1 -> OnboardingReviewTrigger.AFTER_WAKE_UP_TIME
			2 -> OnboardingReviewTrigger.AFTER_ALARM_SET
			3 -> OnboardingReviewTrigger.AFTER_ONBOARDING
			else -> OnboardingReviewTrigger.OFF
		}

		logD("loading feature flags from PostHog: reviewEnabled=$enabled, onboardingReviewTrigger=$onboardingReviewTrigger, minAlarms=$minAlarms, reviewCooldownDays=$cooldownDays, minDaysSinceInstall=$minDaysSinceInstall, feedbackEnabled=$feedbackEnabled, feedbackStartDay=$feedbackStartDay, feedbackCooldownDays=$feedbackCooldownDays, hardPaywall=$isHardPaywall, weeklyRepeatPremium=$isWeeklyRepeatPremium, snoozePremium=$isSnoozePremium, soundPickerPremium=$isSoundPickerPremium, customAlarmVolumePremium=$isCustomAlarmVolumePremium")
		if (minAlarms == null || cooldownDays == null || minDaysSinceInstall == null) {
			this.captureEvent( "loading_featureFlags_failed",
				mapOf(
					"minAlarms" to minAlarms.toString(),
					"coolDownDays" to cooldownDays.toString(),
					"minDaysSinceInstall" to minDaysSinceInstall.toString()
				)
			)
		}
		_featureFlagsData.value = FeatureFlagsData(
					inAppReviewEnabled = enabled && minAlarms != null && cooldownDays != null && minDaysSinceInstall != null,
					onboardingReviewTrigger = onboardingReviewTrigger,
					minAlarmsCreated = minAlarms ?: 3,
					cooldownDays = cooldownDays ?: 8,
					minDaysSinceInstall = minDaysSinceInstall ?: 7,
			feedbackPromptConfig = FeedbackPromptConfig(
				enabled = feedbackEnabled,
				startDay = feedbackStartDay,
				cooldownDays = feedbackCooldownDays,
			),
					isHardPaywallEnabled = isHardPaywall,
					isWeeklyRepeatPremium = isWeeklyRepeatPremium,
				isSnoozePremium = isSnoozePremium,
				isSoundPickerPremium = isSoundPickerPremium,
				isCustomAlarmVolumePremium = isCustomAlarmVolumePremium
		)
	}

	fun isPushNotificationsEnabled(): Boolean =
		prefs.getBoolean(KEY_PUSH_NOTIFICATIONS_ENABLED, true)

	fun setPushNotificationsEnabled(enabled: Boolean) {
		prefs.edit { putBoolean(KEY_PUSH_NOTIFICATIONS_ENABLED, enabled) }
		if (!isEnabled) return

		if (enabled) {
			val appId = FirebaseApp.getInstance().options.projectId ?: return
			FirebaseInstallations.getInstance().id.addOnSuccessListener { fid ->
				if (fid.isNotBlank() && isPushNotificationsEnabled()) {
					PostHog.registerPushNotificationToken(fid, appId = appId)
				}
			}
		} else {
			PostHog.unregisterPushNotificationToken()
		}
	}

	fun captureEvent(event: String, properties: Map<String, Any>): Unit {
		if (!isEnabled) {
//			logD("PostHog disabled: skipping captureEvent($event)")
			return
		}
		PostHog.capture(
			event = event,
			properties = properties
		)
	}

	fun captureLog(message: String, severity: PostHogLogSeverity = PostHogLogSeverity.DEBUG) {
		if (!isEnabled) return
		when (severity) {
			PostHogLogSeverity.TRACE -> PostHog.logger.trace(message)
			PostHogLogSeverity.DEBUG -> PostHog.logger.debug(message)
			PostHogLogSeverity.INFO -> PostHog.logger.info(message)
			PostHogLogSeverity.WARN -> PostHog.logger.warn(message)
			PostHogLogSeverity.ERROR -> PostHog.logger.error(message)
			PostHogLogSeverity.FATAL -> PostHog.logger.fatal(message)
		}
	}


	fun setFcmToken(fid: String) {
		if (!isEnabled) return
		if (isPushNotificationsEnabled()) {
			FirebaseApp.getInstance().options.projectId?.let { appId ->
				PostHog.registerPushNotificationToken(fid, appId = appId)
			}
		}
		PostHog.capture(
			event = "fcm_token_updated",
			properties = mapOf("fcm_token" to fid),
			userProperties = mapOf("fcm_token" to fid)
		)
	}

	fun screen(screenName: String, properties: Map<String, Any>? = null){
		if (!isEnabled) {
			logD("PostHog disabled: skipping screen($screenName)")
			return
		}
		PostHog.screen(screenName, properties)
	}

	 fun identifyAnonymousUser() {

		 if (!isEnabled) return

		 AppSet.getClient(context).appSetIdInfo.addOnCompleteListener { task ->
			 val info = if (task.isSuccessful) task.result else null

			 // App Set ID if available, otherwise a persisted UUID fallback
			 val id: String = info?.id
				 ?: prefs.getString("anonymous_user_id", null)
				 ?: UUID.randomUUID().toString().also { newId ->
					 prefs.edit { putString("anonymous_user_id", newId) }
				 }

			 val baseProps = mapOf(
				 "app_language" to Locale.getDefault().language,
				 "timezone" to TimeZone.getDefault().id,
			 )
			 PostHog.identify(
				 distinctId = id,
				 userProperties = baseProps + if (info != null) mapOf(
					 "app_set_id_scope" to if (info.scope == AppSetIdInfo.SCOPE_APP) "app" else "developer",
					 "id_source" to "app_set_id"
				 ) else mapOf("id_source" to "uuid_fallback")
			 )
			 // ---- RevenueCat link ----
//			 if (Purchases.isConfigured) {
//				 val purchases = Purchases.sharedInstance
//
//				 purchases.setPostHogUserId(id)
//
//				 // Past RC events were sent under RC's own ID, so merge that person into this one (once)
//				 val rcId = purchases.appUserID
//				 val aliasKey = "rc_aliased_$rcId"
//				 if (!prefs.getBoolean(aliasKey, false)) {
//					 PostHog.alias(rcId)
//					 prefs.edit { putBoolean(aliasKey, true) }
//				 }
//			 } else {
//				 logD("RevenueCat not configured, skipping link")
//			 }
		 }
	}
}
