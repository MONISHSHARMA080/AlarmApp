package com.coolapps.digital.alarm.clock.presentation.trigger

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.coolapps.digital.alarm.clock.R

private val MATH_KEYPAD_ROWS = listOf("123", "456", "789")
private val MATH_MAX_WIDTH = 440.dp
private val MATH_LANDSCAPE_MAX_WIDTH = 760.dp
private val COMPACT_HEIGHT_THRESHOLD = 620.dp
private val KEY_HEIGHT_REGULAR = 64.dp
private val KEY_HEIGHT_COMPACT = 50.dp
private val KEY_SPACING = 10.dp
private val LANDSCAPE_PANE_GAP = 24.dp
private val ANSWER_BOX_HEIGHT = 72.dp
private val ANSWER_BOX_RADIUS = 24.dp
private val STAGE_SPACING = 20.dp
private const val ERROR_SHAKE_DP = 8f
private const val ERROR_SHAKE_STEP_MS = 45
private const val SLIDE_DISTANCE_DIVISOR = 3

@Composable
fun MathMissionScreen(
    state: AlarmRingingUiState.MathMission,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val shakeOffset = remember { Animatable(0f) }
    var lastProblemIndex by rememberSaveable { mutableIntStateOf(state.currentProblemIndex) }
    var wasWrongAnswer by rememberSaveable { mutableStateOf(state.isWrongAnswer) }

    LaunchedEffect(state.currentProblemIndex) {
        if (state.currentProblemIndex > lastProblemIndex) {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        }
        lastProblemIndex = state.currentProblemIndex
    }

    LaunchedEffect(state.isWrongAnswer) {
        if (state.isWrongAnswer && !wasWrongAnswer) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
            try {
                for (target in listOf(-ERROR_SHAKE_DP, ERROR_SHAKE_DP, -ERROR_SHAKE_DP / 2f, 0f)) {
                    shakeOffset.animateTo(target, animationSpec = tween(durationMillis = ERROR_SHAKE_STEP_MS))
                }
            } finally {
                shakeOffset.snapTo(0f)
            }
        }
        wasWrongAnswer = state.isWrongAnswer
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        MathMissionContent(
            state = state,
            shakeOffsetDp = { shakeOffset.value },
            onDigit = onDigit,
            onBackspace = onBackspace,
            onSubmit = onSubmit,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}

@Composable
private fun MathMissionContent(
    state: AlarmRingingUiState.MathMission,
    shakeOffsetDp: () -> Float,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier.padding(horizontal = MISSION_SCREEN_PADDING_H, vertical = MISSION_SCREEN_PADDING_V),
        contentAlignment = Alignment.Center,
    ) {
        val isCompactHeight = maxHeight < COMPACT_HEIGHT_THRESHOLD
        val isLandscapeSplit = isCompactHeight && maxWidth > maxHeight
        val keyHeight = if (isCompactHeight) KEY_HEIGHT_COMPACT else KEY_HEIGHT_REGULAR

        if (isLandscapeSplit) {
            Row(
                modifier = Modifier.fillMaxSize().widthIn(max = MATH_LANDSCAPE_MAX_WIDTH),
                horizontalArrangement = Arrangement.spacedBy(LANDSCAPE_PANE_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MissionTopBar(state.currentProblemIndex + 1, state.totalProblems, state.message)
                    MathEquationStage(
                        state.expression, state.input, state.isWrongAnswer, shakeOffsetDp, Modifier.weight(1f),
                    )
                }
                MathKeypad(state.input.isNotEmpty(), keyHeight, onDigit, onBackspace, onSubmit, Modifier.weight(1f))
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = MATH_MAX_WIDTH),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                MissionTopBar(state.currentProblemIndex + 1, state.totalProblems, state.message)
                MathEquationStage(
                    state.expression, state.input, state.isWrongAnswer, shakeOffsetDp, Modifier.weight(1f),
                )
                MathKeypad(state.input.isNotEmpty(), keyHeight, onDigit, onBackspace, onSubmit)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MathEquationStage(
    expression: String,
    input: String,
    isWrongAnswer: Boolean,
    shakeOffsetDp: () -> Float,
    modifier: Modifier = Modifier,
) {
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(STAGE_SPACING, Alignment.CenterVertically),
    ) {
        AnimatedContent(
            targetState = expression,
            transitionSpec = {
                val enter = slideInHorizontally(slideSpec) { w -> w / SLIDE_DISTANCE_DIVISOR } + fadeIn(fadeSpec)
                val exit = slideOutHorizontally(slideSpec) { w -> -w / SLIDE_DISTANCE_DIVISOR } + fadeOut(fadeSpec)
                enter togetherWith exit
            },
            label = "mathExpression",
        ) { currentExpression ->
            Text(
                text = currentExpression,
                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        MathAnswerBox(
            input = input,
            isWrongAnswer = isWrongAnswer,
            shakeOffsetDp = shakeOffsetDp,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MathAnswerBox(
    input: String,
    isWrongAnswer: Boolean,
    shakeOffsetDp: () -> Float,
    modifier: Modifier = Modifier,
) {
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val containerColor by animateColorAsState(
        targetValue = if (isWrongAnswer) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = colorSpec,
        label = "mathAnswerContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            isWrongAnswer -> MaterialTheme.colorScheme.error
            input.isNotEmpty() -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = colorSpec,
        label = "mathAnswerBorder",
    )
    val displayText = when {
        input.isNotEmpty() -> input
        isWrongAnswer -> stringResource(R.string.mission_math_wrong_answer)
        else -> stringResource(R.string.mission_math_answer_hint)
    }
    val textColor = when {
        isWrongAnswer -> MaterialTheme.colorScheme.onErrorContainer
        input.isEmpty() -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        shape = RoundedCornerShape(ANSWER_BOX_RADIUS),
        color = containerColor,
        border = BorderStroke(2.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .height(ANSWER_BOX_HEIGHT)
            .graphicsLayer { translationX = shakeOffsetDp().dp.toPx() },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = displayText,
                style = if (input.isNotEmpty()) {
                    MaterialTheme.typography.headlineLarge.copy(fontFeatureSettings = "tnum")
                } else {
                    MaterialTheme.typography.titleLarge
                },
                color = textColor,
            )
        }
    }
}

@Composable
private fun MathKeypad(
    canSubmit: Boolean,
    keyHeight: Dp,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KEY_SPACING)) {
        MATH_KEYPAD_ROWS.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KEY_SPACING)) {
                row.forEach { digit ->
                    MathDigitKey(
                        digit = digit,
                        keyHeight = keyHeight,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                            onDigit(digit)
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        MathKeypadBottomRow(
            canSubmit = canSubmit,
            keyHeight = keyHeight,
            onDigit = onDigit,
            onBackspace = onBackspace,
            onSubmit = onSubmit,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MathKeypadBottomRow(
    canSubmit: Boolean,
    keyHeight: Dp,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val keyShapes = ButtonDefaults.shapesFor(keyHeight)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KEY_SPACING)) {
        FilledTonalButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onBackspace()
            },
            enabled = canSubmit,
            shapes = keyShapes,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier
                .weight(1f)
                .height(keyHeight),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = stringResource(R.string.mission_math_backspace_desc),
            )
        }
        MathDigitKey(
            digit = '0',
            keyHeight = keyHeight,
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onDigit('0')
            },
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onSubmit()
            },
            enabled = canSubmit,
            shapes = keyShapes,
            modifier = Modifier
                .weight(1f)
                .height(keyHeight),
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.mission_math_submit_desc),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MathDigitKey(
    digit: Char,
    keyHeight: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(keyHeight),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier.height(keyHeight),
    ) {
        Text(
            text = digit.toString(),
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            fontWeight = FontWeight.SemiBold,
        )
    }
}
