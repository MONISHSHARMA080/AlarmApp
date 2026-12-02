package com.coolapps.digital.alarm.clock.presentation.trigger

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.coolapps.digital.alarm.clock.R

private val PHRASE_CARD_RADIUS = 24.dp
private val PHRASE_CARD_BORDER = 1.5.dp
private val PHRASE_CARD_PADDING_H = 20.dp
private val PHRASE_CARD_PADDING_V = 24.dp
private val PHRASE_CARD_SPACING = 20.dp
private val FIELD_RADIUS = 20.dp
private val TYPING_PROGRESS_HEIGHT = 6.dp
private val CHAR_MISMATCH_RADIUS = 6.dp
private val CARET_HEIGHT = 3.dp
private val WORD_LINE_SPACING = 8.dp
private val SECTION_SPACING = 16.dp
private const val PENDING_ALPHA = 0.36f
private const val PENDING_SCALE = 0.93f
private const val MATCHED_POP_SCALE = 1.16f
private const val MATCHED_LIFT_DP = -1.5f
private const val TYPING_SHAKE_OFFSET = 14f
private const val TYPING_SHAKE_STEP_MS = 40
private const val PHRASE_SLIDE_DIVISOR = 3
private const val CARET_VISIBLE_EPSILON = 0.01f

private enum class CharMatchState {
    MATCHED,
    MISMATCH,
    ACTIVE,
    PENDING,
}

private data class PhraseWordToken(
    val text: String,
    val startIndex: Int,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TypingMissionScreen(
    state: AlarmRingingUiState.TypingMission,
    onInputChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val trimmed = state.input.trimStart()
    val hasError = trimmed.length > state.targetPhrase.length ||
        trimmed.indices.any { index -> !trimmed[index].equals(state.targetPhrase[index], ignoreCase = true) }
    val matchedCount = matchedPrefixLength(target = state.targetPhrase, input = trimmed)
    val charProgress by animateFloatAsState(
        targetValue = (matchedCount.toFloat() / state.targetPhrase.length.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "typingCharProgress",
    )
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(hasError, trimmed.length) {
        if (hasError) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
            for (target in listOf(-TYPING_SHAKE_OFFSET, TYPING_SHAKE_OFFSET, 0f)) {
                shakeOffset.animateTo(target, animationSpec = tween(durationMillis = TYPING_SHAKE_STEP_MS))
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.surface,
    ) { innerPadding ->
        TypingMissionContent(
            state = state,
            trimmedInput = trimmed,
            hasError = hasError,
            progress = charProgress,
            shakeOffsetX = shakeOffset.value,
            onInputChanged = onInputChanged,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}

@Composable
private fun TypingMissionContent(
    state: AlarmRingingUiState.TypingMission,
    trimmedInput: String,
    hasError: Boolean,
    progress: Float,
    shakeOffsetX: Float,
    onInputChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .imePadding()
            .padding(horizontal = MISSION_SCREEN_PADDING_H, vertical = MISSION_SCREEN_PADDING_V),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = MISSION_MAX_WIDTH),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SECTION_SPACING),
        ) {
            MissionTopBar(
                currentStep = state.currentPhraseIndex + 1,
                totalSteps = state.totalPhrases,
                message = state.message,
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                TypingPhraseCard(
                    targetPhrase = state.targetPhrase,
                    input = trimmedInput,
                    hasError = hasError,
                    progress = progress,
                    shakeOffsetX = shakeOffsetX,
                )
            }
            TypingInputField(
                value = state.input,
                isError = hasError,
                onValueChange = onInputChanged,
            )
        }
    }
}

@Composable
private fun TypingInputField(
    value: String,
    isError: Boolean,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        isError = isError,
        placeholder = { Text(text = stringResource(R.string.mission_typing_input_hint)) },
        singleLine = true,
        shape = RoundedCornerShape(FIELD_RADIUS),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = { onValueChange(value) }),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TypingPhraseCard(
    targetPhrase: String,
    input: String,
    hasError: Boolean,
    progress: Float,
    shakeOffsetX: Float,
    modifier: Modifier = Modifier,
) {
    val borderColor by animateColorAsState(
        targetValue = if (hasError) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "typingCardBorder",
    )

    Surface(
        shape = RoundedCornerShape(PHRASE_CARD_RADIUS),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(PHRASE_CARD_BORDER, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = shakeOffsetX },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PHRASE_CARD_PADDING_H, vertical = PHRASE_CARD_PADDING_V),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(PHRASE_CARD_SPACING),
        ) {
            TypingPhraseFlow(targetPhrase = targetPhrase, input = input)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TYPING_PROGRESS_HEIGHT)
                    .clip(CircleShape),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TypingPhraseFlow(
    targetPhrase: String,
    input: String,
    modifier: Modifier = Modifier,
) {
    val slideSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    AnimatedContent(
        targetState = targetPhrase,
        transitionSpec = {
            val enter = slideInHorizontally(slideSpec) { w -> w / PHRASE_SLIDE_DIVISOR } + fadeIn(fadeSpec)
            val exit = slideOutHorizontally(slideSpec) { w -> -w / PHRASE_SLIDE_DIVISOR } + fadeOut(fadeSpec)
            enter togetherWith exit
        },
        label = "typingTargetPhrase",
        modifier = modifier.fillMaxWidth(),
    ) { phrase ->
        val tokens = remember(phrase) { splitPhraseTokens(phrase) }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(WORD_LINE_SPACING),
        ) {
            tokens.forEach { token -> AnimatedPhraseWord(token = token, input = input) }
        }
    }
}

@Composable
private fun AnimatedPhraseWord(
    token: PhraseWordToken,
    input: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        token.text.forEachIndexed { offset, targetChar ->
            val index = token.startIndex + offset
            val typedChar = input.getOrNull(index)
            val charState = when {
                typedChar != null && typedChar.equals(targetChar, ignoreCase = true) -> CharMatchState.MATCHED
                typedChar != null -> CharMatchState.MISMATCH
                index == input.length -> CharMatchState.ACTIVE
                else -> CharMatchState.PENDING
            }
            AnimatedPhraseChar(char = targetChar, state = charState)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnimatedPhraseChar(
    char: Char,
    state: CharMatchState,
    modifier: Modifier = Modifier,
) {
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val primaryColor = MaterialTheme.colorScheme.primary
    val textColor by animateColorAsState(
        targetValue = charTargetColor(state),
        animationSpec = colorSpec,
        label = "phraseCharColor",
    )
    val badgeColor by animateColorAsState(
        targetValue = if (state == CharMatchState.MISMATCH) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            Color.Transparent
        },
        animationSpec = colorSpec,
        label = "phraseCharBg",
    )
    val baseScale by animateFloatAsState(
        targetValue = if (state == CharMatchState.PENDING) PENDING_SCALE else 1f,
        animationSpec = spatialSpec,
        label = "phraseCharScale",
    )
    val liftDp by animateFloatAsState(
        targetValue = if (state == CharMatchState.MATCHED) MATCHED_LIFT_DP else 0f,
        animationSpec = spatialSpec,
        label = "phraseCharLift",
    )
    val caretAlpha by animateFloatAsState(
        targetValue = if (state == CharMatchState.ACTIVE) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "phraseCharCaret",
    )
    val popScale = remember { Animatable(1f) }
    LaunchedEffect(state) {
        if (state == CharMatchState.MATCHED) {
            popScale.snapTo(MATCHED_POP_SCALE)
            popScale.animateTo(1f, animationSpec = spatialSpec)
        }
    }

    Text(
        text = char.toString(),
        style = MaterialTheme.typography.headlineSmall.copy(
            fontWeight = if (state == CharMatchState.MATCHED) FontWeight.Bold else FontWeight.Normal,
        ),
        color = textColor,
        modifier = modifier
            .drawBehind { drawCharDecorations(badgeColor, primaryColor, caretAlpha) }
            .graphicsLayer {
                val combinedScale = baseScale * popScale.value
                scaleX = combinedScale
                scaleY = combinedScale
                translationY = liftDp.dp.toPx()
            },
    )
}

@ReadOnlyComposable
@Composable
private fun charTargetColor(state: CharMatchState): Color = when (state) {
    CharMatchState.MATCHED -> MaterialTheme.colorScheme.primary
    CharMatchState.MISMATCH -> MaterialTheme.colorScheme.onErrorContainer
    CharMatchState.ACTIVE -> MaterialTheme.colorScheme.onSurface
    CharMatchState.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = PENDING_ALPHA)
}

private fun DrawScope.drawCharDecorations(
    badgeColor: Color,
    caretColor: Color,
    caretAlpha: Float,
) {
    if (badgeColor.alpha > 0f) {
        val radius = CHAR_MISMATCH_RADIUS.toPx()
        drawRoundRect(color = badgeColor, cornerRadius = CornerRadius(radius, radius))
    }
    if (caretAlpha > CARET_VISIBLE_EPSILON) {
        val caretH = CARET_HEIGHT.toPx()
        drawRoundRect(
            color = caretColor.copy(alpha = caretAlpha),
            topLeft = Offset(0f, size.height - caretH),
            size = Size(size.width, caretH),
            cornerRadius = CornerRadius(caretH / 2f, caretH / 2f),
        )
    }
}

private fun splitPhraseTokens(phrase: String): List<PhraseWordToken> {
    val tokens = mutableListOf<PhraseWordToken>()
    var index = 0
    while (index < phrase.length) {
        val start = index
        while (index < phrase.length && phrase[index] != ' ') {
            index++
        }
        while (index < phrase.length && phrase[index] == ' ') {
            index++
        }
        tokens.add(PhraseWordToken(text = phrase.substring(start, index), startIndex = start))
    }
    return tokens
}

private fun matchedPrefixLength(
    target: String,
    input: String,
): Int {
    val limit = minOf(target.length, input.length)
    var count = 0
    while (count < limit && input[count].equals(target[count], ignoreCase = true)) {
        count++
    }
    return count
}
