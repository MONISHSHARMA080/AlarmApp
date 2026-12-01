package com.coolapps.digital.alarm.clock.presentation.onboarding.flow

import android.app.AlarmManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.coolapps.digital.alarm.clock.data.local.AlarmData
import com.coolapps.digital.alarm.clock.data.preferences.Settings
import com.coolapps.digital.alarm.clock.data.preferences.SettingsSerializer
import com.coolapps.digital.alarm.clock.data.preferences.copy
import com.coolapps.digital.alarm.clock.domain.repository.AlarmRepository
import com.coolapps.digital.alarm.clock.domain.usecase.AlarmsController
import com.coolapps.digital.alarm.clock.error.ErrorHandler
import com.coolapps.digital.alarm.clock.presentation.home.AlarmContainerViewModel
import com.coolapps.digital.alarm.clock.util.Analytics
import com.coolapps.digital.alarm.clock.util.FeatureFlagsData
import com.coolapps.digital.alarm.clock.util.OnboardingReviewTrigger
import com.google.common.truth.Truth.assertThat
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class OnboardingReviewTriggerTest {

	@get:Rule
	val tempFolder = TemporaryFolder()

	private val testDispatcher = UnconfinedTestDispatcher()

	@Before
	fun setUp() {
		Dispatchers.setMain(testDispatcher)
	}

	@After
	fun tearDown() {
		Dispatchers.resetMain()
	}

	private fun createDataStore(): DataStore<Settings> =
		DataStoreFactory.create(
			serializer = SettingsSerializer,
			produceFile = { tempFolder.newFile("settings_${System.nanoTime()}.pb") },
		)

	private fun mockAnalytics(trigger: OnboardingReviewTrigger): Analytics =
		mockk {
			every { featureFlagsData } returns MutableStateFlow(
				FeatureFlagsData(onboardingReviewTrigger = trigger)
			)
			every { captureEvent(any(), any()) } just Runs
			every { screen(any(), any()) } just Runs
		}

	private fun createOnboardingViewModel(
		trigger: OnboardingReviewTrigger,
		dataStore: DataStore<Settings> = createDataStore(),
	): WakeUpOnboardingViewModel {
		val context: Context = ApplicationProvider.getApplicationContext()
		val alarmRepository: AlarmRepository = mockk {
			every { getAlarmsStream() } returns flowOf(emptyList())
		}
		return WakeUpOnboardingViewModel(
			analytics = mockAnalytics(trigger),
			alarmRepository = alarmRepository,
			settingsDataStore = dataStore,
			context = context,
		)
	}

	private fun createHomeViewModel(
		trigger: OnboardingReviewTrigger,
		dataStore: DataStore<Settings> = createDataStore(),
	): AlarmContainerViewModel {
		val context: Context = ApplicationProvider.getApplicationContext()
		val alarmRepository: AlarmRepository = mockk {
			every { getAlarmsStream() } returns flowOf(emptyList())
		}
		return AlarmContainerViewModel(
			analytics = mockAnalytics(trigger),
			alarmRepository = alarmRepository,
			alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager,
			dataStore = dataStore,
			alarmsController = mockk<AlarmsController>(),
			errorHandler = mockk<ErrorHandler>(),
			context = context,
		)
	}

	@Test
	fun `fromFlagValue maps 0-3 and unknown values to expected enum`() {
		assertThat(OnboardingReviewTrigger.fromFlagValue(0)).isEqualTo(OnboardingReviewTrigger.OFF)
		assertThat(OnboardingReviewTrigger.fromFlagValue(1)).isEqualTo(OnboardingReviewTrigger.AFTER_WAKE_UP_TIME)
		assertThat(OnboardingReviewTrigger.fromFlagValue(2)).isEqualTo(OnboardingReviewTrigger.AFTER_ALARM_SET)
		assertThat(OnboardingReviewTrigger.fromFlagValue(3)).isEqualTo(OnboardingReviewTrigger.AFTER_ONBOARDING)
		assertThat(OnboardingReviewTrigger.fromFlagValue(null)).isEqualTo(OnboardingReviewTrigger.OFF)
		assertThat(OnboardingReviewTrigger.fromFlagValue(99)).isEqualTo(OnboardingReviewTrigger.OFF)
	}

	@Test
	fun `flag 0 never triggers review during onboarding or completion`() = runTest {
		val onboardingVm = createOnboardingViewModel(OnboardingReviewTrigger.OFF)
		val homeVm = createHomeViewModel(OnboardingReviewTrigger.OFF)
		val j1 = backgroundScope.launch(testDispatcher) { onboardingVm.displayState.collect {} }
		val j2 = backgroundScope.launch(testDispatcher) { homeVm.alarmControllerUi.collect {} }

		onboardingVm.onNextClicked(OnboardingRoute.WakeUpTime)
		onboardingVm.onAlarmSaved(AlarmData(
			id = 1,
			alarmTime = 1_000L,
			message = "Wake up",
			sound = null,
			isReadyToUse = true,
		))
		homeVm.onOnboardingCompleted()

		assertThat(onboardingVm.displayState.value.showReviewUi).isFalse()
		assertThat(homeVm.alarmControllerUi.value.showReviewUi).isFalse()
		j1.cancel()
		j2.cancel()
	}

	@Test
	fun `flag 1 triggers review only after wake up time submitted`() = runTest {
		val vm = createOnboardingViewModel(OnboardingReviewTrigger.AFTER_WAKE_UP_TIME)
		val job = backgroundScope.launch(testDispatcher) { vm.displayState.collect {} }

		vm.onAlarmSaved(AlarmData(
			id = 1,
			alarmTime = 1_000L,
			message = "Wake up",
			sound = null,
			isReadyToUse = true,
		))
		assertThat(vm.displayState.value.showReviewUi).isFalse()

		vm.onNextClicked(OnboardingRoute.WakeUpTime)
		assertThat(vm.displayState.value.showReviewUi).isTrue()
		job.cancel()
	}

	@Test
	fun `flag 2 triggers review only after alarm is saved`() = runTest {
		val vm = createOnboardingViewModel(OnboardingReviewTrigger.AFTER_ALARM_SET)
		val job = backgroundScope.launch(testDispatcher) { vm.displayState.collect {} }

		vm.onNextClicked(OnboardingRoute.WakeUpTime)
		assertThat(vm.displayState.value.showReviewUi).isFalse()

		vm.onAlarmSaved(AlarmData(
			id = 1,
			alarmTime = 1_000L,
			message = "Wake up",
			sound = null,
			isReadyToUse = true,
		))
		assertThat(vm.displayState.value.showReviewUi).isTrue()
		job.cancel()
	}

	@Test
	fun `flag 3 triggers review on home after onboarding completed`() = runTest {
		val dataStore = createDataStore()
		val onboardingVm = createOnboardingViewModel(OnboardingReviewTrigger.AFTER_ONBOARDING, dataStore)
		val homeVm = createHomeViewModel(OnboardingReviewTrigger.AFTER_ONBOARDING, dataStore)
		val j1 = backgroundScope.launch(testDispatcher) { onboardingVm.displayState.collect {} }
		val j2 = backgroundScope.launch(testDispatcher) { homeVm.alarmControllerUi.collect {} }

		onboardingVm.onNextClicked(OnboardingRoute.WakeUpTime)
		onboardingVm.onAlarmSaved(AlarmData(
			id = 1,
			alarmTime = 1_000L,
			message = "Wake up",
			sound = null,
			isReadyToUse = true,
		))
		assertThat(onboardingVm.displayState.value.showReviewUi).isFalse()

		homeVm.onOnboardingCompleted()
		assertThat(homeVm.alarmControllerUi.value.showReviewUi).isTrue()
		j1.cancel()
		j2.cancel()
	}

	@Test
	fun `onboarding review does not trigger if review was already attempted`() = runTest {
		val dataStore = createDataStore()
		dataStore.updateData { it.copy { lastReviewAttemptedAt = 123_456L } }

		val onboardingVm = createOnboardingViewModel(OnboardingReviewTrigger.AFTER_WAKE_UP_TIME, dataStore)
		val homeVm = createHomeViewModel(OnboardingReviewTrigger.AFTER_ONBOARDING, dataStore)
		val j1 = backgroundScope.launch(testDispatcher) { onboardingVm.displayState.collect {} }
		val j2 = backgroundScope.launch(testDispatcher) { homeVm.alarmControllerUi.collect {} }

		onboardingVm.onNextClicked(OnboardingRoute.WakeUpTime)
		homeVm.onOnboardingCompleted()

		assertThat(onboardingVm.displayState.value.showReviewUi).isFalse()
		assertThat(homeVm.alarmControllerUi.value.showReviewUi).isFalse()
		j1.cancel()
		j2.cancel()
	}
}
