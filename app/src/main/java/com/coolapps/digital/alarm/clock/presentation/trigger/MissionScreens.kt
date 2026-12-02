package com.coolapps.digital.alarm.clock.presentation.trigger

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.coolapps.digital.alarm.clock.R
import com.coolapps.digital.alarm.clock.presentation.picker.missions.AlarmMission
import com.coolapps.digital.alarm.clock.presentation.picker.missions.MissionIllustration
import com.coolapps.digital.alarm.clock.presentation.picker.missions.expressiveAccentContainerColor
import com.coolapps.digital.alarm.clock.presentation.picker.missions.expressiveBackdropShape

private val KEYPAD_ROWS = listOf("123", "456", "789")
private val SHELL_MAX_WIDTH = 520.dp
private val MATH_MAX_WIDTH = 460.dp
private val SCREEN_PADDING_H = 24.dp
private val SCREEN_PADDING_V = 16.dp
private val CONTENT_SPACING = 16.dp
private val PILL_PADDING_H = 16.dp
private val PILL_PADDING_V = 6.dp
private val CARD_RADIUS = 20.dp
private val FIELD_RADIUS = 18.dp
private val KEY_HEIGHT = 60.dp
private val KEY_SPACING = 10.dp
private val ANSWER_BOX_HEIGHT = 68.dp
private val PROGRESS_HEIGHT = 14.dp
private val PROGRESS_RADIUS = 7.dp
private val BADGE_SIZE = 144.dp
private val ILLUSTRATION_WIDTH = 124.dp
private val ILLUSTRATION_HEIGHT = 108.dp
private val PHRASE_PADDING_H = 20.dp
private val PHRASE_PADDING_V = 24.dp

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ShakeMissionScreen(
    state: AlarmRingingUiState.ShakeMission,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val progress by animateFloatAsState(
        targetValue = (state.currentShakes.toFloat() / state.targetShakes).coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "shakeProgress",
    )
    LaunchedEffect(state.currentShakes) {
        if (state.currentShakes > 0) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }

    MissionScreenShell(message = state.message, modifier = modifier) {
        Box(modifier = Modifier.size(BADGE_SIZE), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        color = AlarmMission.SHAKE.expressiveAccentContainerColor(),
                        shape = AlarmMission.SHAKE.expressiveBackdropShape(),
                    ),
            )
            MissionIllustration(
                mission = AlarmMission.SHAKE,
                isSelected = true,
                modifier = Modifier.size(width = ILLUSTRATION_WIDTH, height = ILLUSTRATION_HEIGHT),
            )
        }
        Text(
            text = stringResource(R.string.mission_shake_title),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = stringResource(R.string.mission_progress_counter, state.currentShakes, state.targetShakes),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.primary,
        )
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(PROGRESS_HEIGHT)
                .clip(RoundedCornerShape(PROGRESS_RADIUS)),
        )
        Text(
            text = stringResource(R.string.mission_shake_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun MathMissionScreen(
    state: AlarmRingingUiState.MathMission,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (state.isWrongAnswer) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    MissionScreenShell(
        message = state.message,
        progress = state.currentProblemIndex + 1 to state.totalProblems,
        maxWidth = MATH_MAX_WIDTH,
        modifier = modifier,
    ) {
        Text(
            text = state.expression,
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        Surface(
            shape = RoundedCornerShape(CARD_RADIUS),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(2.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(ANSWER_BOX_HEIGHT),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = state.input.ifEmpty { stringResource(R.string.mission_math_answer_hint) },
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (state.input.isEmpty()) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
        }
        if (state.isWrongAnswer) {
            Text(
                text = stringResource(R.string.mission_math_wrong_answer),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        MathKeypad(
            canSubmit = state.input.isNotEmpty(),
            onDigit = onDigit,
            onBackspace = onBackspace,
            onSubmit = onSubmit,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TypingMissionScreen(
    state: AlarmRingingUiState.TypingMission,
    onInputChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val trimmed = state.input.trimStart()
    val hasError = trimmed.length > state.targetPhrase.length ||
        trimmed.indices.any { i -> !trimmed[i].equals(state.targetPhrase[i], ignoreCase = true) }

    MissionScreenShell(
        message = state.message,
        progress = state.currentPhraseIndex + 1 to state.totalPhrases,
        modifier = modifier,
    ) {
        Text(
            text = stringResource(R.string.mission_typing_title),
            style = MaterialTheme.typography.headlineMediumEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Surface(
            shape = RoundedCornerShape(CARD_RADIUS),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = buildHighlightedPhrase(target = state.targetPhrase, input = trimmed),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PHRASE_PADDING_H, vertical = PHRASE_PADDING_V),
            )
        }
        OutlinedTextField(
            value = state.input,
            onValueChange = onInputChanged,
            isError = hasError,
            placeholder = { Text(text = stringResource(R.string.mission_typing_input_hint)) },
            singleLine = true,
            shape = RoundedCornerShape(FIELD_RADIUS),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { onInputChanged(state.input) }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun MissionScreenShell(
    message: String,
    modifier: Modifier = Modifier,
    progress: Pair<Int, Int>? = null,
    maxWidth: Dp = SHELL_MAX_WIDTH,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = SCREEN_PADDING_H, vertical = SCREEN_PADDING_V),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = maxWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(CONTENT_SPACING),
            ) {
                if (progress != null) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            text = stringResource(R.string.mission_progress_counter, progress.first, progress.second),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = PILL_PADDING_H, vertical = PILL_PADDING_V),
                        )
                    }
                }
                if (message.isNotEmpty()) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                content()
            }
        }
    }
}

@Composable
private fun MathKeypad(
    canSubmit: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(KEY_SPACING)) {
        KEYPAD_ROWS.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KEY_SPACING)) {
                row.forEach { digit ->
                    MathDigitKey(
                        digit = digit,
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
            onDigit = onDigit,
            onBackspace = onBackspace,
            onSubmit = onSubmit,
        )
    }
}

@Composable
private fun MathKeypadBottomRow(
    canSubmit: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(KEY_SPACING)) {
        FilledTonalButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onBackspace()
            },
            shape = RoundedCornerShape(CARD_RADIUS),
            modifier = Modifier.weight(1f).height(KEY_HEIGHT),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Backspace,
                contentDescription = stringResource(R.string.mission_math_backspace_desc),
            )
        }
        MathDigitKey(
            digit = '0',
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onDigit('0')
            },
            modifier = Modifier.weight(1f),
        )
        Button(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                onSubmit()
            },
            enabled = canSubmit,
            shape = RoundedCornerShape(CARD_RADIUS),
            modifier = Modifier.weight(1f).height(KEY_HEIGHT),
        ) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = stringResource(R.string.mission_math_submit_desc),
            )
        }
    }
}

@Composable
private fun MathDigitKey(
    digit: Char,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        shape = RoundedCornerShape(CARD_RADIUS),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = modifier.height(KEY_HEIGHT),
    ) {
        Text(
            text = digit.toString(),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Medium,
        )
    }
}

@ReadOnlyComposable
@Composable
private fun buildHighlightedPhrase(
    target: String,
    input: String,
): AnnotatedString {
    val matchedColor = MaterialTheme.colorScheme.primary
    val mismatchColor = MaterialTheme.colorScheme.error
    val pendingColor = MaterialTheme.colorScheme.onSurfaceVariant

    return buildAnnotatedString {
        target.forEachIndexed { index, targetChar ->
            val typedChar = input.getOrNull(index)
            val color = when {
                typedChar == null -> pendingColor
                typedChar.equals(targetChar, ignoreCase = true) -> matchedColor
                else -> mismatchColor
            }
            withStyle(SpanStyle(color = color)) {
                append(targetChar)
            }
        }
    }
}
