package com.coolapps.digital.alarm.clock.presentation.onboarding.flow

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coolapps.digital.alarm.clock.R
import com.coolapps.digital.alarm.clock.data.local.AlarmData
import com.coolapps.digital.alarm.clock.data.local.RepeatDays
import com.coolapps.digital.alarm.clock.data.preferences.Settings
import com.coolapps.digital.alarm.clock.data.preferences.copy
import com.coolapps.digital.alarm.clock.domain.repository.AlarmRepository
import com.coolapps.digital.alarm.clock.presentation.picker.AlarmEditorMode
import com.coolapps.digital.alarm.clock.presentation.util.permissions.PermissionUtils
import com.coolapps.digital.alarm.clock.util.Analytics
import com.coolapps.digital.alarm.clock.util.OnboardingReviewTrigger
import com.coolapps.digital.alarm.clock.util.recordInAppReviewResult
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@HiltViewModel
class WakeUpOnboardingViewModel @Inject constructor(
	val analytics: Analytics,
	alarmRepository: AlarmRepository,
	private val settingsDataStore: DataStore<Settings>,
	@ApplicationContext private val context: Context,
) : ViewModel() {

	private val _displayState = MutableStateFlow(WakeUpOnboardingUiState())
	private var hasTriggeredReview = false
	private var reviewTriggerSource: String? = null

	val displayState: StateFlow<WakeUpOnboardingUiState> = combine(
		_displayState,
		alarmRepository.getAlarmsStream(),
	) { uiState, alarmList ->
		val alarm = uiState.savedAlarmId?.let { id ->
			alarmList.firstOrNull { it.id == id } ?: uiState.alarmData
		}
		uiState.copy(alarmData = alarm)
	}.stateIn(
		scope = viewModelScope,
		started = SharingStarted.WhileSubscribed(5_000),
		initialValue = WakeUpOnboardingUiState(),
	)

	init {
		refreshPermissions()
	}

	fun refreshPermissions() {
		val missing = PermissionUtils.getRequiredPermissionSteps(context)
		val allCriticalGranted = PermissionUtils.allCriticalPermissionsGranted(context)
		_displayState.update {
			it.copy(missingSteps = missing, allCriticalGranted = allCriticalGranted)
		}
	}

	fun onWakeUpTimeChanged(hour: Int, minute: Int) {
		_displayState.update { it.copy(wakeUpHour = hour, wakeUpMinute = minute) }
	}

	fun onAlarmSaved(alarm: AlarmData) {
		_displayState.update { it.copy(savedAlarmId = alarm.id, alarmData = alarm) }
		maybeTriggerReview(OnboardingReviewTrigger.AFTER_ALARM_SET, "onboarding_alarm_set")
	}

	fun resolveEditorMode(): AlarmEditorMode {
		val saved = displayState.value.alarmData ?: _displayState.value.alarmData
		return if (saved != null) AlarmEditorMode.Edit(saved) else AlarmEditorMode.Create(buildPresetAlarm())
	}

	private fun buildPresetAlarm(): AlarmData {
		val state = _displayState.value
		val zoneId = ZoneId.systemDefault()
		val today = LocalDate.now(zoneId)
		val millis = today.atTime(LocalTime.of(state.wakeUpHour, state.wakeUpMinute))
			.atZone(zoneId)
			.toInstant()
			.toEpochMilli()

		val rolled = AlarmData(
			alarmTime = millis,
			message = context.getString(R.string.onboarding_wakeup_default_alarm_message),
			sound = null,
			isReadyToUse = true,
			repeatDays = RepeatDays.WEEKDAYS,
		).rollOverIfTimeIntervalPassed()

		if (rolled.getNextAlarmTriggerTime() != null) return rolled

		val tomorrowMillis = Instant.ofEpochMilli(rolled.alarmTime)
			.atZone(zoneId)
			.plusDays(1)
			.toInstant()
			.toEpochMilli()
		return rolled.copy(alarmTime = tomorrowMillis).rollOverIfTimeIntervalPassed()
	}

	fun onNextClicked(currentStep: OnboardingRoute): OnboardingRoute? {
		val currentState = _displayState.value
		analytics.captureEvent(
			"onboarding_next_clicked",
			mapOf("step" to currentStep.stepName, "onBoardingUiState" to displayState.value.toString()),
		)

		if (currentStep == OnboardingRoute.WakeUpTime) {
			analytics.captureEvent(
				"onboarding_wakeup_time_submitted",
				mapOf(
					"hour" to currentState.wakeUpHour,
					"minute" to currentState.wakeUpMinute,
				),
			)
			maybeTriggerReview(OnboardingReviewTrigger.AFTER_WAKE_UP_TIME, "onboarding_wake_up_time")
		}

		return when (currentStep) {
			OnboardingRoute.WakeUpTime -> OnboardingRoute.Permission
			OnboardingRoute.Permission -> OnboardingRoute.CreateFirstAlarm
			OnboardingRoute.CreateFirstAlarm -> OnboardingRoute.AlarmPreview
			OnboardingRoute.AlarmPreview -> null
		}
	}

	fun onPreviousClicked(currentStep: OnboardingRoute) {
		analytics.captureEvent("onboarding_previous_clicked", mapOf("step" to currentStep.stepName))
	}

	fun onInAppReviewConsumed(task: Task<ReviewInfo>) {
		_displayState.update { it.copy(showReviewUi = false) }
		val source = reviewTriggerSource
		viewModelScope.launch {
			withContext(NonCancellable) {
				recordInAppReviewResult(
					task = task,
					analytics = analytics,
					dataStore = settingsDataStore,
					triggerSource = source,
				)
			}
		}
	}

	private fun maybeTriggerReview(expectedTrigger: OnboardingReviewTrigger, source: String) {
		if (hasTriggeredReview) return
		val trigger = analytics.featureFlagsData.value?.onboardingReviewTrigger ?: return
		if (trigger != expectedTrigger) return
		hasTriggeredReview = true
		reviewTriggerSource = source
		viewModelScope.launch {
			if (settingsDataStore.data.first().lastReviewAttemptedAt == 0L) {
				_displayState.update { it.copy(showReviewUi = true) }
			}
		}
	}

	fun finishOnboarding(onFinished: () -> Unit = {}) {
		analytics.captureEvent("onboarding_finished", emptyMap())
		viewModelScope.launch {
			withContext(NonCancellable) {
				settingsDataStore.updateData { data ->
					if (data.installEpochTimeMs == 0L) {
						data.copy {
							isFirstLaunch = false
							installEpochTimeMs = System.currentTimeMillis()
						}
					} else {
						data.copy {
							isFirstLaunch = false
						}
					}
				}
			}
			onFinished()
		}
	}
}
