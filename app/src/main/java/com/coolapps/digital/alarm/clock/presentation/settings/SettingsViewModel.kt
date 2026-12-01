package com.coolapps.digital.alarm.clock.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coolapps.digital.alarm.clock.data.billing.EntitlementManager
import com.coolapps.digital.alarm.clock.util.Analytics
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

@HiltViewModel
class SettingsViewModel @Inject constructor(
	private val analytics: Analytics,
	private val entitlementManager: EntitlementManager, // <-- add

)  : ViewModel() {

	val isPremium: StateFlow<Boolean> = entitlementManager.isPremium

	private val _pushNotificationsEnabled = MutableStateFlow(analytics.isPushNotificationsEnabled())
	val pushNotificationsEnabled: StateFlow<Boolean> = _pushNotificationsEnabled.asStateFlow()

	fun setPushNotificationsEnabled(enabled: Boolean) {
		_pushNotificationsEnabled.value = enabled
		analytics.setPushNotificationsEnabled(enabled)
	}

	fun submitFeedback(feedback: String): Unit {
		viewModelScope.launch {
			analytics.captureEvent("feedback given", mapOf(
				"feedback" to feedback
			))
		}

	}

	fun captureEvent(title: String, properties: Map<String, Any> ): Unit {
		viewModelScope.launch {
			analytics.captureEvent(title, properties)
		}
	}

}
