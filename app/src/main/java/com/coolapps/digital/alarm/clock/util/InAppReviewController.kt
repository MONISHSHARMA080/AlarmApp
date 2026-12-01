package com.coolapps.digital.alarm.clock.util

import android.app.Activity
import androidx.datastore.core.DataStore
import com.coolapps.digital.alarm.clock.data.preferences.Settings
import com.coolapps.digital.alarm.clock.data.preferences.copy
import com.coolapps.digital.alarm.clock.presentation.logD
import com.google.android.gms.tasks.Task
import com.google.android.play.core.review.ReviewException
import com.google.android.play.core.review.ReviewInfo
import com.google.android.play.core.review.ReviewManagerFactory
import com.google.android.play.core.review.model.ReviewErrorCode
import jakarta.inject.Inject
import jakarta.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Singleton
class InAppReviewController @Inject constructor(
	private val analytics: Analytics,
	private val dataStore: DataStore<Settings>,
) {
	private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
	private val _showReview = MutableStateFlow(false)
	val showReview: StateFlow<Boolean> = _showReview.asStateFlow()

	@Volatile
	var isReviewInProgress: Boolean = false
		private set

	private var hasRequestedOnboardingReview = false

	fun requestReview() {
		if (isReviewInProgress) return
		isReviewInProgress = true
		_showReview.value = true
	}

	fun requestOnboardingReview(expected: OnboardingReviewTrigger) {
		if (hasRequestedOnboardingReview || isReviewInProgress) return
		if (analytics.featureFlagsData.value?.onboardingReviewTrigger != expected) return
		hasRequestedOnboardingReview = true
		scope.launch {
			if (dataStore.data.first().lastReviewAttemptedAt == 0L) {
				isReviewInProgress = true
				_showReview.value = true
			}
		}
	}

	fun launchIfPending(activity: Activity) {
		if (!_showReview.compareAndSet(true, false)) return
		val manager = ReviewManagerFactory.create(activity)
		manager.requestReviewFlow().addOnCompleteListener { task ->
			if (task.isSuccessful) {
				if (activity.isFinishing || activity.isDestroyed) {
					isReviewInProgress = false
					return@addOnCompleteListener
				}
				manager.launchReviewFlow(activity, task.result)
					.addOnCompleteListener { onReviewCompleted(task) }
			} else {
				onReviewCompleted(task)
			}
		}
	}

	private fun onReviewCompleted(task: Task<ReviewInfo>) {
		isReviewInProgress = false
		val isSuccessful = task.isSuccessful
		val reviewException = task.exception as? ReviewException
		val message = reviewException?.message ?: ""
		val statusCode = reviewException?.statusCode ?: ""
		val stackTrace = reviewException?.stackTrace ?: ""
		val cause = reviewException?.cause ?: ""
		val status = reviewException?.status ?: ""
		val errorCode = reviewException?.errorCode ?: ""
		val isTransientFailure = !isSuccessful && errorCode == ReviewErrorCode.INTERNAL_ERROR

		logD("review flow completed, success=$isSuccessful, error_code=$errorCode, left_state_unchanged/isTransientFailure =$isTransientFailure")

		analytics.captureEvent(
			"in_app_review_shown",
			mapOf(
				"success" to isSuccessful,
				"error_code" to errorCode,
				"error_message" to message,
				"left_state_unchanged" to isTransientFailure,
				"status_code" to statusCode,
				"stack_trace" to stackTrace,
				"cause" to cause,
				"status" to status,
			),
		)

		if (!isTransientFailure) {
			scope.launch {
				dataStore.updateData {
					it.copy { lastReviewAttemptedAt = System.currentTimeMillis() }
				}
			}
		}
	}
}
