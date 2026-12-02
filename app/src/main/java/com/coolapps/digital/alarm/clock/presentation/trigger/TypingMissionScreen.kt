package com.coolapps.digital.alarm.clock.presentation.trigger

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.coolapps.digital.alarm.clock.R

private val PHRASE_CARD_RADIUS = 24.dp
private val PHRASE_CARD_BORDER_IDLE = 1.5.dp
private val PHRASE_CARD_BORDER_ACTIVE = 2.dp
private val PHRASE_CARD_PADDING_H = 20.dp
private val PHRASE_CARD_PADDING_V = 28.dp
private val PHRASE_CARD_SPACING = 22.dp
private val TOP_TO_CARD_SPACING = 40.dp
private val CARD_TO_HINT_SPACING = 12.dp
private val TYPING_PROGRESS_HEIGHT = 6.dp
private val CHAR_MISMATCH_RADIUS = 6.dp
private val CARET_HEIGHT = 3.dp
private val WORD_LINE_SPACING = 8.dp
private const val PENDING_ALPHA_ACTIVE = 0.36f
private const val PENDING_ALPHA_IDLE = 0.52f
private const val PENDING_SCALE = 0.94f
private const val MATCHED_POP_SCALE = 1.16f
private const val MATCHED_LIFT_DP = -1.5f
private const val ERROR_CONTAINER_TINT_ALPHA = 0.25f
private const val TYPING_SHAKE_DP = 6f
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

private data class TypingCardState(
    val targetPhrase: String,
    val input: String,
    val isActive: Boolean,
    val hasError: Boolean,
    val progress: Float,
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
    var lastMatchedCount by rememberSaveable(state.targetPhrase) { mutableIntStateOf(matchedCount) }
    var lastInputLength by rememberSaveable(state.targetPhrase) { mutableIntStateOf(trimmed.length) }
    var hadError by rememberSaveable(state.targetPhrase) { mutableStateOf(hasError) }
    val charProgress by animateFloatAsState(
        targetValue = (matchedCount.toFloat() / state.targetPhrase.length.coerceAtLeast(1)).coerceIn(0f, 1f),
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "typingCharProgress",
    )
    val shakeOffset = remember { Animatable(0f) }

    LaunchedEffect(matchedCount) {
        if (matchedCount > lastMatchedCount) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        lastMatchedCount = matchedCount
    }

    LaunchedEffect(hasError, trimmed.length) {
        val newlyErrored = hasError && (!hadError || trimmed.length > lastInputLength)
        hadError = hasError
        lastInputLength = trimmed.length
        if (newlyErrored) {
            view.performHapticFeedback(HapticFeedbackConstants.REJECT)
            try {
                for (target in listOf(-TYPING_SHAKE_DP, TYPING_SHAKE_DP, 0f)) {
                    shakeOffset.animateTo(target, animationSpec = tween(durationMillis = TYPING_SHAKE_STEP_MS))
                }
            } finally {
                shakeOffset.snapTo(0f)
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
            shakeOffsetDp = { shakeOffset.value },
            onInputChanged = onInputChanged,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun TypingMissionContent(
    state: AlarmRingingUiState.TypingMission,
    trimmedInput: String,
    hasError: Boolean,
    progress: Float,
    shakeOffsetDp: () -> Float,
    onInputChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val isImeVisible = WindowInsets.isImeVisible
    val isActive = isFocused && isImeVisible
    val hintAlpha by animateFloatAsState(
        targetValue = if (isActive) 0f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "typingTapHintAlpha",
    )
    val cardState = TypingCardState(
        targetPhrase = state.targetPhrase,
        input = trimmedInput,
        isActive = isActive,
        hasError = hasError,
        progress = progress,
    )

    Box(
        modifier = modifier.padding(horizontal = MISSION_SCREEN_PADDING_H, vertical = MISSION_SCREEN_PADDING_V),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = MISSION_MAX_WIDTH)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            MissionTopBar(
                currentStep = state.currentPhraseIndex + 1,
                totalSteps = state.totalPhrases,
                message = state.message,
            )
            Spacer(modifier = Modifier.height(TOP_TO_CARD_SPACING))
            UnifiedTypingField(
                cardState = cardState,
                isFocused = isFocused,
                shakeOffsetDp = shakeOffsetDp,
                onFocusChanged = { focused -> isFocused = focused },
                onInputChanged = onInputChanged,
            )
            Spacer(modifier = Modifier.height(CARD_TO_HINT_SPACING))
            Text(
                text = stringResource(R.string.mission_typing_input_hint),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { alpha = hintAlpha },
            )
        }
    }
}

@Composable
private fun UnifiedTypingField(
    cardState: TypingCardState,
    isFocused: Boolean,
    shakeOffsetDp: () -> Float,
    onFocusChanged: (Boolean) -> Unit,
    onInputChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val textFieldValue = TextFieldValue(
        text = cardState.input,
        selection = TextRange(cardState.input.length),
    )

    BasicTextField(
        value = textFieldValue,
        onValueChange = { updated -> onInputChanged(updated.text.trimStart()) },
        singleLine = true,
        cursorBrush = SolidColor(Color.Transparent),
        textStyle = MaterialTheme.typography.headlineSmall.copy(color = Color.Transparent),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = {}),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .onFocusChanged { focusState -> onFocusChanged(focusState.isFocused) }
            .pointerInput(isFocused) {
                detectTapGestures {
                    if (isFocused) {
                        keyboardController?.show()
                    } else {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        focusRequester.requestFocus()
                    }
                }
            },
        decorationBox = { innerTextField ->
            TypingPhraseSurface(
                cardState = cardState,
                shakeOffsetDp = shakeOffsetDp,
                hiddenInput = innerTextField,
            )
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TypingPhraseSurface(
    cardState: TypingCardState,
    shakeOffsetDp: () -> Float,
    modifier: Modifier = Modifier,
    hiddenInput: @Composable () -> Unit,
) {
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val containerColor by animateColorAsState(
        targetValue = cardContainerColor(cardState),
        animationSpec = colorSpec,
        label = "typingCardContainer",
    )
    val borderColor by animateColorAsState(
        targetValue = cardBorderColor(cardState),
        animationSpec = colorSpec,
        label = "typingCardBorder",
    )
    val borderWidth by animateDpAsState(
        targetValue = if (cardState.isActive || cardState.hasError) {
            PHRASE_CARD_BORDER_ACTIVE
        } else {
            PHRASE_CARD_BORDER_IDLE
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "typingCardBorderWidth",
    )

    Surface(
        shape = RoundedCornerShape(PHRASE_CARD_RADIUS),
        color = containerColor,
        border = BorderStroke(borderWidth, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = shakeOffsetDp().dp.toPx() },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(modifier = Modifier.matchParentSize().alpha(0f)) { hiddenInput() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = PHRASE_CARD_PADDING_H, vertical = PHRASE_CARD_PADDING_V),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(PHRASE_CARD_SPACING),
            ) {
                TypingPhraseFlow(
                    targetPhrase = cardState.targetPhrase,
                    input = cardState.input,
                    isActive = cardState.isActive,
                )
                LinearProgressIndicator(
                    progress = { cardState.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(TYPING_PROGRESS_HEIGHT)
                        .clip(CircleShape),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TypingPhraseFlow(
    targetPhrase: String,
    input: String,
    isActive: Boolean,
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
        val overflow = if (input.length > phrase.length) input.substring(phrase.length) else ""
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalArrangement = Arrangement.spacedBy(WORD_LINE_SPACING),
        ) {
            tokens.forEach { token -> AnimatedPhraseWord(token = token, input = input, isActive = isActive) }
            if (overflow.isNotEmpty()) {
                Row(verticalAlignment = Alignment.Bottom) {
                    overflow.forEach { extraChar ->
                        AnimatedPhraseChar(char = extraChar, state = CharMatchState.MISMATCH, isActive = isActive)
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedPhraseWord(
    token: PhraseWordToken,
    input: String,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.Bottom) {
        token.text.forEachIndexed { offset, targetChar ->
            val index = token.startIndex + offset
            val typedChar = input.getOrNull(index)
            val charState = when {
                typedChar != null && typedChar.equals(targetChar, ignoreCase = true) -> CharMatchState.MATCHED
                typedChar != null -> CharMatchState.MISMATCH
                isActive && index == input.length -> CharMatchState.ACTIVE
                else -> CharMatchState.PENDING
            }
            AnimatedPhraseChar(char = targetChar, state = charState, isActive = isActive)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AnimatedPhraseChar(
    char: Char,
    state: CharMatchState,
    isActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val colorSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val primaryColor = MaterialTheme.colorScheme.primary
    val textColor by animateColorAsState(
        targetValue = charTargetColor(state = state, isActive = isActive),
        animationSpec = colorSpec,
        label = "phraseCharColor",
    )
    val badgeColor = animateColorAsState(
        targetValue = charBadgeColor(state),
        animationSpec = colorSpec,
        label = "phraseCharBg",
    )
    val baseScale = animateFloatAsState(
        targetValue = if (state == CharMatchState.PENDING) PENDING_SCALE else 1f,
        animationSpec = spatialSpec,
        label = "phraseCharScale",
    )
    val liftDp = animateFloatAsState(
        targetValue = if (state == CharMatchState.MATCHED) MATCHED_LIFT_DP else 0f,
        animationSpec = spatialSpec,
        label = "phraseCharLift",
    )
    val caretAlpha = animateFloatAsState(
        targetValue = if (state == CharMatchState.ACTIVE) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "phraseCharCaret",
    )
    val popScale = remember { Animatable(1f) }
    LaunchedEffect(state) {
        try {
            if (state == CharMatchState.MATCHED) {
                popScale.snapTo(MATCHED_POP_SCALE)
                popScale.animateTo(1f, animationSpec = spatialSpec)
            }
        } finally {
            popScale.snapTo(1f)
        }
    }

    Text(
        text = char.toString(),
        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
        color = textColor,
        modifier = modifier
            .drawBehind { drawCharDecorations(badgeColor.value, primaryColor, caretAlpha.value) }
            .graphicsLayer {
                val combinedScale = baseScale.value * popScale.value
                scaleX = combinedScale
                scaleY = combinedScale
                translationY = liftDp.value.dp.toPx()
            },
    )
}

@ReadOnlyComposable
@Composable
private fun charTargetColor(
    state: CharMatchState,
    isActive: Boolean,
): Color = when (state) {
    CharMatchState.MATCHED -> MaterialTheme.colorScheme.primary
    CharMatchState.MISMATCH -> MaterialTheme.colorScheme.onErrorContainer
    CharMatchState.ACTIVE -> MaterialTheme.colorScheme.onSurface
    CharMatchState.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant.copy(
        alpha = if (isActive) PENDING_ALPHA_ACTIVE else PENDING_ALPHA_IDLE,
    )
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

@ReadOnlyComposable
@Composable
private fun cardContainerColor(cardState: TypingCardState): Color = when {
    cardState.hasError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = ERROR_CONTAINER_TINT_ALPHA)
    cardState.isActive -> MaterialTheme.colorScheme.surfaceContainer
    else -> MaterialTheme.colorScheme.surfaceContainerLow
}

@ReadOnlyComposable
@Composable
private fun cardBorderColor(cardState: TypingCardState): Color = when {
    cardState.hasError -> MaterialTheme.colorScheme.error
    cardState.isActive -> MaterialTheme.colorScheme.primary
    else -> MaterialTheme.colorScheme.outlineVariant
}

@ReadOnlyComposable
@Composable
private fun charBadgeColor(state: CharMatchState): Color =
    if (state == CharMatchState.MISMATCH) MaterialTheme.colorScheme.errorContainer else Color.Transparent
