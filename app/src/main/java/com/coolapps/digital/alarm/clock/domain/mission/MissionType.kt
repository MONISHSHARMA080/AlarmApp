package com.coolapps.digital.alarm.clock.domain.mission

import kotlinx.serialization.Serializable
import kotlin.math.sqrt
import kotlin.random.Random

const val DEFAULT_SHAKES = 20
const val DEFAULT_MATH_PROBLEMS = 3
const val DEFAULT_TYPING_PHRASES = 1
private const val GRAVITY_EARTH = 9.80665f
private const val DEFAULT_SHAKE_THRESHOLD_G = 2.2f
private const val DEFAULT_SHAKE_DEBOUNCE_MS = 300L
private const val OPERATION_COUNT = 3
private val ADD_RANGE = 12..49
private val SUB_RANGE = 20..65
private val MUL_RANGE = 3..12

@Serializable
enum class MissionType {
    RANDOM,
    SHAKE,
    MATH,
    TYPING,
    ;

    fun resolveConcrete(
        includeShake: Boolean = true,
        random: Random = Random.Default,
    ): MissionType {
        if (this != RANDOM) return this
        val pool = if (includeShake) CONCRETE_MISSIONS else NON_SHAKE_MISSIONS
        return pool[random.nextInt(pool.size)]
    }

    companion object {
        val CONCRETE_MISSIONS: List<MissionType> = listOf(SHAKE, MATH, TYPING)
        val NON_SHAKE_MISSIONS: List<MissionType> = listOf(MATH, TYPING)
    }
}

data class AccelSample(
    val x: Float,
    val y: Float,
    val z: Float,
    val timestampMs: Long,
)

class ShakeDetector(
    private val thresholdG: Float = DEFAULT_SHAKE_THRESHOLD_G,
    private val debounceMs: Long = DEFAULT_SHAKE_DEBOUNCE_MS,
) {
    private var lastShakeTimestampMs: Long = Long.MIN_VALUE

    fun onSample(sample: AccelSample): Boolean {
        val gForce = sqrt(sample.x * sample.x + sample.y * sample.y + sample.z * sample.z) / GRAVITY_EARTH
        if (gForce < thresholdG) return false
        if (lastShakeTimestampMs != Long.MIN_VALUE && sample.timestampMs - lastShakeTimestampMs < debounceMs) {
            return false
        }
        lastShakeTimestampMs = sample.timestampMs
        return true
    }
}

data class MathProblem(
    val expression: String,
    val answer: Int,
)

fun generateMathProblems(
    count: Int,
    random: Random = Random.Default,
): List<MathProblem> = List(count.coerceAtLeast(1)) {
    when (random.nextInt(OPERATION_COUNT)) {
        0 -> {
            val a = random.nextInt(ADD_RANGE.first, ADD_RANGE.last + 1)
            val b = random.nextInt(ADD_RANGE.first, ADD_RANGE.last + 1)
            MathProblem("$a + $b", a + b)
        }
        1 -> {
            val a = random.nextInt(SUB_RANGE.first, SUB_RANGE.last + 1)
            val b = random.nextInt(ADD_RANGE.first, a)
            MathProblem("$a - $b", a - b)
        }
        else -> {
            val a = random.nextInt(MUL_RANGE.first, MUL_RANGE.last + 1)
            val b = random.nextInt(MUL_RANGE.first, MUL_RANGE.last + 1)
            MathProblem("$a × $b", a * b)
        }
    }
}

fun isTypingMatch(input: String, target: String): Boolean =
    input.trim().equals(target.trim(), ignoreCase = true)
