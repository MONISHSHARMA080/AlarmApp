package com.coolapps.digital.alarm.clock.presentation.trigger

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.coolapps.digital.alarm.clock.data.sensor.ShakeSensorSource
import com.coolapps.digital.alarm.clock.domain.mission.MathProblem
import com.coolapps.digital.alarm.clock.domain.mission.DEFAULT_MATH_PROBLEMS
import com.coolapps.digital.alarm.clock.domain.mission.DEFAULT_SHAKES
import com.coolapps.digital.alarm.clock.domain.mission.DEFAULT_TYPING_PHRASES
import com.coolapps.digital.alarm.clock.domain.mission.MissionType
import com.coolapps.digital.alarm.clock.domain.mission.ShakeDetector
import com.coolapps.digital.alarm.clock.domain.mission.generateMathProblems
import com.coolapps.digital.alarm.clock.domain.mission.isTypingMatch
import com.coolapps.digital.alarm.clock.domain.repository.AlarmRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import jakarta.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.minutes

internal const val MAX_MATH_INPUT_LENGTH = 6

@HiltViewModel
class AlarmRingingViewModel @Inject constructor(
    private val alarmRepository: AlarmRepository,
    private val shakeSensorSource: ShakeSensorSource,
) : ViewModel() {

    private val _uiState = MutableStateFlow<AlarmRingingUiState>(AlarmRingingUiState.Loading)
    val uiState: StateFlow<AlarmRingingUiState> = _uiState.asStateFlow()

    private var loadedAlarmId: Int? = null
    private var loadJob: Job? = null
    private var shakeJob: Job? = null
    private var timeoutJob: Job? = null
    private var mathProblems: List<MathProblem> = emptyList()
    private var typingPhrases: List<String> = emptyList()

    fun loadAlarm(
        alarmId: Int,
        fallbackMessage: String,
        fallbackRingDurationInMin: Long,
        typingPhrasePool: List<String>,
    ) {
        val active = _uiState.value !is AlarmRingingUiState.Loading && _uiState.value !is AlarmRingingUiState.Dismissed
        if (loadedAlarmId == alarmId && active) return

        loadedAlarmId = alarmId
        loadJob?.cancel()
        shakeJob?.cancel()
        timeoutJob?.cancel()

        loadJob = viewModelScope.launch {
            val alarm = if (alarmId > 0) alarmRepository.getAlarmById(alarmId) else null
            if (alarm == null) {
                Log.w("AlarmRingingViewModel", "Alarm $alarmId not found in DB; falling back to normal ringing")
            }
            val message = alarm?.message ?: fallbackMessage
            val durationMin = (alarm?.ringDurationInMin ?: fallbackRingDurationInMin).coerceAtLeast(1L)
            timeoutJob = viewModelScope.launch {
                delay(durationMin.minutes)
                dismissAlarm()
            }
            val configuredMission = alarm?.mission
            val resolvedMission = if (configuredMission == MissionType.RANDOM) {
                configuredMission.resolveConcrete(includeShake = shakeSensorSource.accelerometerSamples() != null)
            } else {
                configuredMission
            }
            when (resolvedMission) {
                null, MissionType.RANDOM -> {
                    _uiState.value = AlarmRingingUiState.NormalRinging(message)
                }

                MissionType.SHAKE -> {
                    startShakeMission(message)
                }

                MissionType.MATH -> {
                    mathProblems = generateMathProblems(DEFAULT_MATH_PROBLEMS)
                    _uiState.value = AlarmRingingUiState.MathMission(
                        message = message,
                        currentProblemIndex = 0,
                        totalProblems = mathProblems.size,
                        expression = mathProblems.first().expression,
                    )
                }

                MissionType.TYPING -> {
                    typingPhrases = typingPhrasePool.shuffled().take(DEFAULT_TYPING_PHRASES)
                    _uiState.value = AlarmRingingUiState.TypingMission(
                        message = message,
                        currentPhraseIndex = 0,
                        totalPhrases = typingPhrases.size,
                        targetPhrase = typingPhrases.first(),
                    )
                }
            }
        }
    }

    fun onStopNormalAlarm() {
        if (_uiState.value is AlarmRingingUiState.NormalRinging) dismissAlarm()
    }

    fun onMathInputChanged(rawInput: String) {
        val sanitized = rawInput.filter(Char::isDigit).take(MAX_MATH_INPUT_LENGTH)
        _uiState.update { state ->
            if (state !is AlarmRingingUiState.MathMission || sanitized == state.input) {
                state
            } else {
                state.copy(input = sanitized, isWrongAnswer = false)
            }
        }
    }

    fun onMathSubmit() {
        val state = _uiState.value as? AlarmRingingUiState.MathMission ?: return
        if (state.input.isEmpty()) return
        val expected = mathProblems.getOrNull(state.currentProblemIndex)?.answer ?: return
        if (state.input.toIntOrNull() != expected) {
            _uiState.value = state.copy(input = "", isWrongAnswer = true)
            return
        }
        val nextIndex = state.currentProblemIndex + 1
        if (nextIndex >= mathProblems.size) {
            dismissAlarm()
        } else {
            _uiState.value = state.copy(
                currentProblemIndex = nextIndex,
                expression = mathProblems[nextIndex].expression,
                input = "",
                isWrongAnswer = false,
            )
        }
    }

    fun onTypingInputChanged(text: String) {
        val state = _uiState.value as? AlarmRingingUiState.TypingMission ?: return
        if (!isTypingMatch(text, state.targetPhrase)) {
            _uiState.value = state.copy(input = text)
            return
        }
        val nextIndex = state.currentPhraseIndex + 1
        if (nextIndex >= typingPhrases.size) {
            dismissAlarm()
        } else {
            _uiState.value = state.copy(
                currentPhraseIndex = nextIndex,
                targetPhrase = typingPhrases[nextIndex],
                input = "",
            )
        }
    }

    private fun startShakeMission(message: String) {
        val samples = shakeSensorSource.accelerometerSamples()
        if (samples == null) {
            _uiState.value = AlarmRingingUiState.NormalRinging(message)
            return
        }
        _uiState.value = AlarmRingingUiState.ShakeMission(message, currentShakes = 0, targetShakes = DEFAULT_SHAKES)
        val detector = ShakeDetector()
        shakeJob = viewModelScope.launch {
            samples.collect { sample ->
                if (!detector.onSample(sample)) return@collect
                val current = _uiState.value as? AlarmRingingUiState.ShakeMission ?: return@collect
                val nextCount = current.currentShakes + 1
                if (nextCount >= current.targetShakes) {
                    dismissAlarm()
                } else {
                    _uiState.value = current.copy(currentShakes = nextCount)
                }
            }
            if (_uiState.value is AlarmRingingUiState.ShakeMission) {
                _uiState.value = AlarmRingingUiState.NormalRinging(message)
            }
        }
    }

    private fun dismissAlarm() {
        loadJob?.cancel()
        shakeJob?.cancel()
        timeoutJob?.cancel()
        _uiState.value = AlarmRingingUiState.Dismissed
    }
}

sealed interface AlarmRingingUiState {
    data object Loading : AlarmRingingUiState
    data class NormalRinging(val message: String) : AlarmRingingUiState
    data class ShakeMission(
        val message: String,
        val currentShakes: Int,
        val targetShakes: Int,
    ) : AlarmRingingUiState
    data class MathMission(
        val message: String,
        val currentProblemIndex: Int,
        val totalProblems: Int,
        val expression: String,
        val input: String = "",
        val isWrongAnswer: Boolean = false,
    ) : AlarmRingingUiState
    data class TypingMission(
        val message: String,
        val currentPhraseIndex: Int,
        val totalPhrases: Int,
        val targetPhrase: String,
        val input: String = "",
    ) : AlarmRingingUiState
    data object Dismissed : AlarmRingingUiState
}
