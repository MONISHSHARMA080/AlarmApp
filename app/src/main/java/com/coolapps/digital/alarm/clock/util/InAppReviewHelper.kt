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

fun launchInAppReviewFlow(
	activity: Activity,
	onComplete: (Task<ReviewInfo>) -> Unit,
) {
	val manager = ReviewManagerFactory.create(activity)
	manager.requestReviewFlow().addOnCompleteListener { task ->
		if (task.isSuccessful) {
			manager.launchReviewFlow(activity, task.result)
				.addOnCompleteListener { onComplete(task) }
		} else {
			onComplete(task)
		}
	}
}

suspend fun recordInAppReviewResult(
	task: Task<ReviewInfo>,
	analytics: Analytics,
	dataStore: DataStore<Settings>,
	triggerSource: String? = null,
) {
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

	val properties = buildMap<String, Any> {
		put("success", isSuccessful)
		put("error_code", errorCode)
		put("error_message", message)
		put("left_state_unchanged", isTransientFailure)
		put("status_code", statusCode)
		put("stack_trace", stackTrace)
		put("cause", cause)
		put("status", status)
		if (triggerSource != null) {
			put("trigger_source", triggerSource)
		}
	}
	analytics.captureEvent("in_app_review_shown", properties)

	if (!isTransientFailure) {
		dataStore.updateData {
			it.copy { lastReviewAttemptedAt = System.currentTimeMillis() }
		}
	}
}
