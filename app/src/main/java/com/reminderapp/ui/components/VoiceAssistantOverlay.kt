package com.reminderapp.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.reminderapp.domain.model.Reminder
import com.reminderapp.speech.SpeechState
import com.reminderapp.ui.addreminder.AddReminderViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceAssistantOverlay(
    onDismiss: () -> Unit,
    onNavigateToAddReminder: () -> Unit,
    viewModel: AddReminderViewModel = hiltViewModel(key = "voice_overlay")
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val readyForSpeech by viewModel.readyForSpeech.collectAsState()
    val audioLevel by viewModel.audioLevel.collectAsState()

    var sessionText by remember { mutableStateOf("") }
    var parsedReminder by remember { mutableStateOf<Reminder?>(null) }
    var parseConfidence by remember { mutableFloatStateOf(1f) }
    var permissionDenied by remember { mutableStateOf(false) }
    var ownsSession by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDenied = false
            ownsSession = true
            viewModel.startVoiceInput()
        } else {
            permissionDenied = true
        }
    }

    fun requestOrStartMic() {
        when {
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED -> {
                permissionDenied = false
                viewModel.clearError()
                ownsSession = true
                viewModel.startVoiceInput()
            }
            else -> micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.resetSaveState()
        requestOrStartMic()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && permissionDenied) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                ) {
                    permissionDenied = false
                    ownsSession = true
                    viewModel.startVoiceInput()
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

    LaunchedEffect(speechState, ownsSession) {
        if (!ownsSession) return@LaunchedEffect
        when (val state = speechState) {
            is SpeechState.PartialResult -> sessionText = state.text
            is SpeechState.Result -> {
                sessionText = state.text
                if (parsedReminder == null && state.text.isNotBlank()) {
                    val result = viewModel.parseInput(state.text)
                    parsedReminder = viewModel.buildReminderFromParse(result)
                    parseConfidence = result.confidence
                    ownsSession = false
                    viewModel.resetSpeechState()
                }
            }
            is SpeechState.Error -> {
                ownsSession = false
            }
            else -> {}
        }
    }

    val statusText = when {
        permissionDenied -> "Microphone permission is off"
        isListening && !readyForSpeech -> "Starting microphone…"
        isListening && sessionText.isBlank() -> "Speak now"
        isListening -> "Listening…"
        speechState is SpeechState.Error -> (speechState as SpeechState.Error).message
        sessionText.isNotBlank() -> "Is this right?"
        else -> "Say what to remember, and when"
    }

    val confirmed = parsedReminder

    ModalBottomSheet(
        onDismissRequest = {
            if (ownsSession) {
                ownsSession = false
                viewModel.cancelVoiceInput()
            }
            onDismiss()
        },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        if (confirmed != null) {
            ConfirmationContent(
                reminder = confirmed,
                confidence = parseConfidence,
                errorMessage = uiState.error,
                onSave = { viewModel.saveReminder(confirmed) },
                onEdit = {
                    viewModel.clearError()
                    viewModel.stashForEdit(confirmed)
                    onNavigateToAddReminder()
                    onDismiss()
                },
                onCancel = {
                    viewModel.clearError()
                    parsedReminder = null
                }
            )
        } else Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(top = 16.dp, bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp, 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
            )

            AssistantVisualizer(
                isListening = isListening,
                readyForSpeech = readyForSpeech,
                hasError = speechState is SpeechState.Error || permissionDenied,
                audioLevel = audioLevel
            )

            Text(
                text = statusText,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                color = if (speechState is SpeechState.Error) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 96.dp)
                    .animateContentSize(),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (sessionText.isBlank()) {
                        Text(
                            text = "Try saying",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "“Kal shaam 6 baje mummy ko call karna”\n“Remind me to pay rent every month on 1st”",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    } else {
                        Text(
                            text = sessionText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (permissionDenied) {
                Button(
                    onClick = {
                        val activity = context.findActivity()
                        val showRationale = activity != null &&
                            ActivityCompat.shouldShowRequestPermissionRationale(
                                activity,
                                Manifest.permission.RECORD_AUDIO
                            )
                        if (showRationale) {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        } else {
                            context.openAppSettings()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text("Enable microphone")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            ownsSession = false
                            viewModel.cancelVoiceInput()
                            sessionText = ""
                            parsedReminder = null
                            requestOrStartMic()
                        },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Try again")
                    }

                    Button(
                        onClick = {
                            if (isListening) {
                                viewModel.stopVoiceInput()
                            } else {
                                sessionText = ""
                                parsedReminder = null
                                requestOrStartMic()
                            }
                        },
                        modifier = Modifier.weight(1f).height(56.dp),
                        shape = RoundedCornerShape(28.dp)
                    ) {
                        Icon(
                            imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (isListening) "Done" else "Listen")
                    }

                    FilledTonalIconButton(
                        onClick = {
                            if (ownsSession) {
                                ownsSession = false
                                viewModel.cancelVoiceInput()
                            }
                            onDismiss()
                        },
                        modifier = Modifier.size(56.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Cancel")
                    }
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun Context.openAppSettings() {
    startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
        }
    )
}

@Composable
private fun AssistantVisualizer(
    isListening: Boolean,
    readyForSpeech: Boolean,
    hasError: Boolean,
    audioLevel: Float
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val errorColor = MaterialTheme.colorScheme.error
    val infiniteTransition = rememberInfiniteTransition(label = "assistant")

    val breathe by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring"
    )
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val initRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "initRotation"
    )

    // Smooth the raw mic level so bars and halo move organically without jitter.
    val level by animateFloatAsState(
        targetValue = if (isListening && readyForSpeech) audioLevel else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "level"
    )
    val coreScale by animateFloatAsState(
        targetValue = when {
            isListening && readyForSpeech -> 1f + level * 0.1f
            isListening -> 0.98f
            else -> 0.92f
        },
        label = "core"
    )

    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(164.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val orbRadius = 42.dp.toPx()

            if (isListening) {
                // Soft gradient ambient glow behind the orb
                val glowRadius = orbRadius * (1.55f + level * 0.45f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = 0.24f + level * 0.16f),
                            secondary.copy(alpha = 0.12f + level * 0.1f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = center
                )

                if (!readyForSpeech) {
                    // Spinning arc while recognizer initializes
                    val arcRadius = orbRadius + 10.dp.toPx()
                    drawArc(
                        brush = Brush.sweepGradient(
                            listOf(Color.Transparent, primary, secondary)
                        ),
                        startAngle = initRotation,
                        sweepAngle = 220f,
                        useCenter = false,
                        topLeft = Offset(center.x - arcRadius, center.y - arcRadius),
                        size = androidx.compose.ui.geometry.Size(arcRadius * 2f, arcRadius * 2f),
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                } else {
                    // Two expanding phase-offset pulse rings
                    listOf(0f, 0.5f).forEach { offset ->
                        val phase = (breathe + offset) % 1f
                        val ringRadius = orbRadius * (1.08f + phase * 0.75f)
                        drawCircle(
                            color = lerp(primary, secondary, phase).copy(alpha = (1f - phase) * 0.28f),
                            radius = ringRadius,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }

                    // 32 radial equalizer bars reactive to audio level
                    val barCount = 32
                    val innerR = orbRadius + 8.dp.toPx()
                    val minLen = 3.dp.toPx()
                    val maxExtra = 22.dp.toPx()
                    val barStroke = 2.6.dp.toPx()

                    for (i in 0 until barCount) {
                        val angle = (i.toFloat() / barCount) * (2.0 * PI).toFloat()
                        val harmonic = (sin(wavePhase * 2f + i * 0.6f) + 1f) * 0.5f
                        val ripple = (cos(wavePhase * 3f - i * 0.9f) + 1f) * 0.5f
                        val energy = (0.14f + level * 0.86f) * (0.45f + 0.55f * (harmonic * 0.65f + ripple * 0.35f))
                        val barLen = minLen + maxExtra * energy

                        val cosA = cos(angle)
                        val sinA = sin(angle)
                        val start = Offset(center.x + innerR * cosA, center.y + innerR * sinA)
                        val end = Offset(center.x + (innerR + barLen) * cosA, center.y + (innerR + barLen) * sinA)
                        val barColor = lerp(primary, secondary, (sin(angle + wavePhase) + 1f) * 0.5f)
                            .copy(alpha = 0.5f + 0.5f * energy)

                        drawLine(
                            color = barColor,
                            start = start,
                            end = end,
                            strokeWidth = barStroke,
                            cap = StrokeCap.Round
                        )
                    }
                }
            } else if (hasError) {
                drawCircle(
                    color = errorColor.copy(alpha = 0.12f),
                    radius = orbRadius + 10.dp.toPx(),
                    center = center
                )
            }
        }

        val orbBrush = when {
            isListening -> Brush.linearGradient(listOf(primary, secondary))
            hasError -> Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.errorContainer,
                    MaterialTheme.colorScheme.errorContainer
                )
            )
            else -> Brush.linearGradient(
                listOf(
                    MaterialTheme.colorScheme.surfaceContainerHighest,
                    MaterialTheme.colorScheme.surfaceContainerHigh
                )
            )
        }

        Surface(
            modifier = Modifier
                .size(84.dp)
                .scale(coreScale),
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = if (isListening) 8.dp else 0.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(orbBrush),
                contentAlignment = Alignment.Center
            ) {
                if (isListening && readyForSpeech) {
                    val onOrb = MaterialTheme.colorScheme.onPrimary
                    Canvas(modifier = Modifier.size(38.dp, 26.dp)) {
                        val weights = listOf(0.5f, 0.85f, 1f, 0.85f, 0.5f)
                        val barW = 3.5.dp.toPx()
                        val gap = (size.width - barW * weights.size) / (weights.size - 1)
                        val centerY = size.height / 2f
                        weights.forEachIndexed { idx, w ->
                            val mod = (sin(wavePhase * 2.5f + idx * 1.1f) + 1f) * 0.5f
                            val fraction = (0.24f + level * 0.76f) * (0.55f + 0.45f * mod) * w
                            val halfH = (size.height * fraction.coerceIn(0.18f, 1f)) / 2f
                            val x = idx * (barW + gap) + barW / 2f
                            drawLine(
                                color = onOrb,
                                start = Offset(x, centerY - halfH),
                                end = Offset(x, centerY + halfH),
                                strokeWidth = barW,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                } else {
                    Icon(
                        imageVector = if (hasError) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = null,
                        tint = when {
                            isListening -> MaterialTheme.colorScheme.onPrimary
                            hasError -> MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }
    }
}
