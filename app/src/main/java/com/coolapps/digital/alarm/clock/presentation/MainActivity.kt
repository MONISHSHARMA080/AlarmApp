package com.coolapps.digital.alarm.clock.presentation

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.coolapps.digital.alarm.clock.presentation.navigation.NavigationStack
import com.coolapps.digital.alarm.clock.presentation.navigation.NavigationViewModel
import com.coolapps.digital.alarm.clock.presentation.navigation.Screen
import androidx.work.WorkManager
import com.posthog.android.PostHogAndroid
import com.coolapps.digital.alarm.clock.util.Analytics
import com.coolapps.digital.alarm.clock.util.InAppReviewController
import com.coolapps.digital.alarm.clock.util.NotificationHandler
import dagger.hilt.android.AndroidEntryPoint
import jakarta.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

	private val navViewModel: NavigationViewModel by viewModels()
	@Inject lateinit var analytics: Analytics
	@Inject lateinit var notificationHandler: NotificationHandler
	@Inject lateinit var inAppReviewController: InAppReviewController
	private val coroutineScope = CoroutineScope(Dispatchers.Main)

	override fun onCreate(savedInstanceState: Bundle?) {
		val splashScreen = installSplashScreen()
		super.onCreate(savedInstanceState)
		splashScreen.setKeepOnScreenCondition { navViewModel.isFirstLaunch.value == null }
		val deepLinkScreen: Screen? = parseDeepLinkIntent(intent)

		coroutineScope.launch(Dispatchers.Main) {
			notificationHandler.createNotificationChannels()
			WorkManager.getInstance(this@MainActivity).cancelUniqueWork("engagement-worker")
		}

		try {
			enableEdgeToEdge()

			setContent {
				val showReview by inAppReviewController.showReview.collectAsStateWithLifecycle()
				LaunchedEffect(showReview) {
					if (showReview) {
						inAppReviewController.launchIfPending(this@MainActivity)
					}
				}
				ExpressiveAlarmTheme {
					NavigationStack(
						navViewModel = navViewModel,
						deepLinkScreen = deepLinkScreen
					)
				}
			}
		} catch (e: Exception) {
			logD(" \n\n\n\n\n\n [FATAL] --> error occurred in the onCreate, and it is ${e}\n}")
			analytics.captureEvent("main activity class got error", mapOf(
				"error Exception" to e.toString()
			))
		}
	}

	override fun onNewIntent(intent: Intent) {
		super.onNewIntent(intent)
		setIntent(intent)
		if (analytics.isEnabled) {
			PostHogAndroid.capturePushNotificationOpened(intent)
		}
	}

	fun parseDeepLinkIntent(intent: Intent?): Screen? {
		if (intent == null || intent.action != Intent.ACTION_VIEW) return null
		val data: Uri = intent.data ?: return null
		logD("Deep link is data:$data and intent.data:${intent.data} intent.action: ${intent.action} and intent:$intent")
		return when (data.scheme) {
			"alarmapp" if data.host == "home" -> Screen.AlarmContainer
			"alarmapp" if data.host == "settings" -> Screen.SettingsScreen
			"alarmapp" if data.host == "create" -> Screen.AlarmCreateRoute
			"alarmapp" if data.host == "onboarding" -> Screen.OnboardingScreen
			else -> null
		}
	}
}

fun logD(message: String): Unit {
	Log.d("AAAAA", message)
}
