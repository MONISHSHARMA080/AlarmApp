package com.coolapps.digital.alarm.clock.presentation.picker.missions

import androidx.annotation.StringRes
import com.coolapps.digital.alarm.clock.R
import com.coolapps.digital.alarm.clock.domain.mission.MissionType

enum class AlarmMission(
	val id: String,
	val analyticsName: String,
	@param:StringRes val titleRes: Int,
	@param:StringRes val descriptionRes: Int
) {
    RANDOM(
        id = "random",
        analyticsName = "Random",
        titleRes = R.string.mission_random_title,
        descriptionRes = R.string.mission_random_desc,
    ),
	SHAKE(
		id = "shake",
		analyticsName = "Shake",
		titleRes = R.string.mission_shake_title,
		descriptionRes = R.string.mission_shake_desc
	),
	TYPING(
		id = "typing",
		analyticsName = "Typing",
		titleRes = R.string.mission_typing_title,
		descriptionRes = R.string.mission_typing_desc
	),
	MATH(
		id = "math",
		analyticsName = "Math",
		titleRes = R.string.mission_math_title,
		descriptionRes = R.string.mission_math_desc
	),
	ITEM_HUNT(
		id = "item_hunt",
		analyticsName = "Item hunt",
		titleRes = R.string.mission_item_hunt_title,
		descriptionRes = R.string.mission_item_hunt_desc
	),
	STEPS(
		id = "steps",
		analyticsName = "Steps",
		titleRes = R.string.mission_steps_title,
		descriptionRes = R.string.mission_steps_desc
	),
	PUSH_UPS(
		id = "push_ups",
		analyticsName = "Push-ups",
		titleRes = R.string.mission_push_ups_title,
		descriptionRes = R.string.mission_push_ups_desc
	);

	fun toMissionType(): MissionType? = when (this) {
        RANDOM -> MissionType.RANDOM
		SHAKE -> MissionType.SHAKE
		TYPING -> MissionType.TYPING
		MATH -> MissionType.MATH
		ITEM_HUNT, STEPS, PUSH_UPS -> null
	}

	companion object {
		fun fromType(type: MissionType): AlarmMission = when (type) {
            MissionType.RANDOM -> RANDOM
			MissionType.SHAKE -> SHAKE
			MissionType.MATH -> MATH
			MissionType.TYPING -> TYPING
		}
	}
}
