package com.reminderapp.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.core.content.ContextCompat
import androidx.compose.animation.*
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reminderapp.domain.model.Reminder
import com.reminderapp.domain.model.RecurrenceType
import com.reminderapp.domain.model.recurrenceLabel
import com.reminderapp.ui.addreminder.AddReminderViewModel
import com.reminderapp.ui.theme.LocalIsGlassTheme
import com.reminderapp.ui.theme.glassBorder
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantInputBar(
    onDismiss: () -> Unit,
    onNavigateToAddReminder: () -> Unit,
    viewModel: AddReminderViewModel = hiltViewModel(key = "assistant_bar")
) {
    var inputText by remember { mutableStateOf("") }
    var parsedReminder by remember { mutableStateOf<Reminder?>(null) }
    var parseConfidence by remember { mutableFloatStateOf(1f) }
    var permissionDenied by remember { mutableStateOf(false) }
    var ownsSession by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDenied = false
            keyboardController?.hide()
            ownsSession = true
            viewModel.startVoiceInput()
        } else {
            permissionDenied = true
        }
    }

    fun requestOrStartMic() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            permissionDenied = false
            keyboardController?.hide()
            viewModel.clearError()
            ownsSession = true
            viewModel.startVoiceInput()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val speechState by viewModel.speechState.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val readyForSpeech by viewModel.readyForSpeech.collectAsState()
    val audioLevel by viewModel.audioLevel.collectAsState()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && permissionDenied) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    permissionDenied = false
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (ownsSession) {
                ownsSession = false
                viewModel.cancelVoiceInput()
            }
        }
    }

    LaunchedEffect(uiState.saveSuccess) {
        if (uiState.saveSuccess) {
            viewModel.resetSaveState()
            onDismiss()
        }
    }

    val submit: () -> Unit = {
        if (inputText.isNotBlank()) {
            if (ownsSession) {
                ownsSession = false
                viewModel.cancelVoiceInput()
            }
            viewModel.clearError()
            val result = viewModel.parseInput(inputText)
            parsedReminder = viewModel.buildReminderFromParse(result)
            parseConfidence = result.confidence
            keyboardController?.hide()
        }
    }

    LaunchedEffect(speechState, ownsSession) {
        if (!ownsSession) return@LaunchedEffect
        when (val state = speechState) {
            is com.reminderapp.speech.SpeechState.PartialResult -> {
                if (isListening) inputText = state.text
            }
            is com.reminderapp.speech.SpeechState.Result -> {
                inputText = state.text
                if (state.text.isNotBlank() && parsedReminder == null) {
                    val result = viewModel.parseInput(state.text)
                    parsedReminder = viewModel.buildReminderFromParse(result)
                    parseConfidence = result.confidence
                    ownsSession = false
                    viewModel.resetSpeechState()
                }
            }
            is com.reminderapp.speech.SpeechState.Error -> {
                ownsSession = false
            }
            else -> {}
        }
    }

    LaunchedEffect(Unit) {
        viewModel.resetSaveState()
        focusRequester.requestFocus()
    }

    val parsePreview = remember(inputText) {
        if (inputText.isBlank()) null else viewModel.parseInput(inputText)
    }
    val previewFormatter = remember { DateTimeFormatter.ofPattern("EEE, MMM d · h:mm a") }
    val examplePhrases = listOf("in 10 minutes", "kal subah 9 baje", "tomorrow 5pm", "every Monday 8am")

    val isGlass = LocalIsGlassTheme.current
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(16.dp),
        shape = MaterialTheme.shapes.extraLarge,
        tonalElevation = if (isGlass) 0.dp else 2.dp,
        shadowElevation = if (isGlass) 12.dp else 8.dp,
        border = if (isGlass) glassBorder() else null,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            IconButton(
                onClick = {
                    if (ownsSession) {
                        ownsSession = false
                        viewModel.cancelVoiceInput()
                    }
                    onDismiss()
                },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
                    .size(32.dp)
            ) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close",
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }

            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(bottom = 12.dp, end = 32.dp)
                ) {
                    when {
                        isListening -> {
                            VoiceLevelIndicator(level = audioLevel)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (readyForSpeech) "Speak now" else "Starting microphone…",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        permissionDenied -> {
                            Icon(
                                Icons.Default.MicOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Microphone is off — tap to enable",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.clickable {
                                    context.startActivity(
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                    )
                                }
                            )
                        }
                        speechState is com.reminderapp.speech.SpeechState.Error -> {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = (speechState as com.reminderapp.speech.SpeechState.Error).message,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> {
                            Icon(
                                Icons.Default.ShortText,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Natural language",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .onKeyEvent { event ->
                                if (event.type == KeyEventType.KeyDown &&
                                    (event.key == Key.Enter || event.key == Key.NumPadEnter)
                                ) {
                                    submit()
                                    true
                                } else {
                                    false
                                }
                            },
                        placeholder = { 
                            Text(
                                "e.g. Call mom tomorrow at 5pm",
                                style = MaterialTheme.typography.bodyLarge
                            ) 
                        },
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submit() }),
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    if (isListening) {
                                        viewModel.stopVoiceInput()
                                    } else {
                                        requestOrStartMic()
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = if (isListening) "Stop listening" else "Voice input",
                                    tint = if (isListening) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    )

                    Button(
                        onClick = { submit() },
                        enabled = inputText.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.ArrowUpward, contentDescription = "Parse")
                    }
                }

                if (!isListening) {
                    Row(
                        modifier = Modifier
                            .padding(top = 8.dp)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        examplePhrases.forEach { phrase ->
                            AssistChip(
                                onClick = { inputText = phrase },
                                label = { Text(phrase, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                parsePreview?.let { preview ->
                    val whenText = preview.dateTime?.format(previewFormatter) ?: "time not found"
                    val repeatText = if (preview.recurrenceType != RecurrenceType.NONE) {
                        " · ${com.reminderapp.domain.model.recurrenceLabel(preview.recurrenceType, preview.recurrenceValue).lowercase()}"
                    } else {
                        ""
                    }
                    Text(
                        text = "${preview.title.ifBlank { "Reminder" }} · $whenText$repeatText",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (preview.confidence < 0.8f) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(top = 10.dp, end = 8.dp)
                    )
                }
            }
        }
    }

    parsedReminder?.let { reminder ->
        ConfirmationSheet(
            reminder = reminder,
            confidence = parseConfidence,
            errorMessage = uiState.error,
            onSave = { viewModel.saveReminder(reminder) },
            onEdit = {
                viewModel.clearError()
                viewModel.stashForEdit(reminder)
                onNavigateToAddReminder()
                onDismiss()
            },
            onCancel = {
                viewModel.clearError()
                parsedReminder = null
            }
        )
    }
}

@Composable
private fun VoiceLevelIndicator(level: Float, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val smoothLevel by animateFloatAsState(
        targetValue = level,
        animationSpec = spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
        label = "voiceLevel"
    )
    val infiniteTransition = rememberInfiniteTransition(label = "inlineVoice")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "inlinePhase"
    )

    Canvas(modifier = modifier.size(width = 30.dp, height = 18.dp)) {
        val weights = listOf(0.45f, 0.72f, 0.92f, 1f, 0.92f, 0.72f, 0.45f)
        val barWidth = 2.4.dp.toPx()
        val gap = (size.width - barWidth * weights.size) / (weights.size - 1)
        val centerY = size.height / 2f
        val brush = Brush.verticalGradient(listOf(primary, secondary))

        weights.forEachIndexed { idx, w ->
            val ripple = (sin(phase * 2f + idx * 0.9f) + 1f) * 0.5f
            val fraction = (0.22f + smoothLevel * 0.78f) * (0.55f + 0.45f * ripple) * w
            val halfH = (size.height * fraction.coerceIn(0.18f, 1f)) / 2f
            val x = idx * (barWidth + gap) + barWidth / 2f
            drawLine(
                brush = brush,
                start = Offset(x, centerY - halfH),
                end = Offset(x, centerY + halfH),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmationSheet(
    reminder: Reminder,
    confidence: Float = 1f,
    errorMessage: String? = null,
    onSave: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        ConfirmationContent(
            reminder = reminder,
            confidence = confidence,
            errorMessage = errorMessage,
            onSave = onSave,
            onEdit = onEdit,
            onCancel = onCancel
        )
    }
}

@Composable
fun ConfirmationContent(
    reminder: Reminder,
    confidence: Float = 1f,
    errorMessage: String? = null,
    onSave: () -> Unit,
    onEdit: () -> Unit,
    onCancel: () -> Unit
) {
    val dateFormatter = DateTimeFormatter.ofPattern("EEE, d MMM")
    val timeFormatter = DateTimeFormatter.ofPattern("h:mm a")

    Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Save this reminder?",
                style = MaterialTheme.typography.headlineSmall
            )

            if (confidence < 0.8f) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = "Check details, I might have guessed some",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        MaterialTheme.shapes.large
                    )
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = reminder.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${reminder.reminderDateTime.format(dateFormatter)} · ${reminder.reminderDateTime.format(timeFormatter)}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (reminder.notificationMode == com.reminderapp.domain.model.NotificationMode.ALARM) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Alarm,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Rings as an alarm",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (reminder.recurrenceType != RecurrenceType.NONE) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Repeat,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = reminder.recurrenceLabel(),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (errorMessage != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TextButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Edit details")
                }
                Button(
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save")
                }
            }
        }
}
