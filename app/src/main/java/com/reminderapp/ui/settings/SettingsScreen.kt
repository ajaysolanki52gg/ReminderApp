package com.reminderapp.ui.settings

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.reminderapp.data.repository.SettingsRepository
import com.reminderapp.data.repository.ThemeMode
import com.reminderapp.data.repository.ThemePalette
import com.reminderapp.domain.model.NotificationMode
import com.reminderapp.ui.theme.AppPrimary
import com.reminderapp.ui.theme.CoastalPrimary
import com.reminderapp.ui.theme.GlassBackdrop
import com.reminderapp.ui.theme.GlassPrimary
import com.reminderapp.ui.theme.IndigoPrimary
import com.reminderapp.ui.theme.LocalIsGlassTheme
import com.reminderapp.ui.theme.glassBorder
import com.reminderapp.speech.SpeechLanguages
import com.reminderapp.util.BackupRestoreManager
import com.reminderapp.util.requestAlarmReliabilityPermissionsIfNeeded
import com.reminderapp.ui.components.MinutesInputDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

// ─── ViewModel ────────────────────────────────────────────────────────────────

data class SettingsUiState(
    val defaultNotificationMode: NotificationMode = NotificationMode.NOTIFICATION,
    val defaultSnoozeDuration: Int = 10,
    val speechLanguage: String = SpeechLanguages.DEVICE_DEFAULT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themePalette: ThemePalette = ThemePalette.OCEAN,
    val statusMessage: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val backupRestoreManager: BackupRestoreManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        settingsRepository.settings
            .onEach { settings ->
                _uiState.update {
                    it.copy(
                        defaultNotificationMode = settings.defaultNotificationMode,
                        defaultSnoozeDuration = settings.defaultSnoozeDuration,
                        speechLanguage = settings.speechLanguage,
                        themeMode = settings.themeMode,
                        themePalette = settings.themePalette
                    )
                }
            }.launchIn(viewModelScope)
    }

    fun setDefaultMode(mode: NotificationMode) {
        viewModelScope.launch { settingsRepository.setDefaultNotificationMode(mode) }
    }

    fun setDefaultSnooze(minutes: Int) {
        viewModelScope.launch { settingsRepository.setDefaultSnoozeDuration(minutes) }
    }

    fun setSpeechLanguage(languageTag: String) {
        viewModelScope.launch { settingsRepository.setSpeechLanguage(languageTag) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setThemePalette(palette: ThemePalette) {
        viewModelScope.launch { settingsRepository.setThemePalette(palette) }
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val result = backupRestoreManager.exportBackup(uri)
            _uiState.update {
                it.copy(statusMessage = if (result.isSuccess) "Backup exported successfully" else "Export failed: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val result = backupRestoreManager.importBackup(uri)
            _uiState.update {
                it.copy(statusMessage = result.fold(
                    onSuccess = { count -> "Imported $count reminders" },
                    onFailure = { e -> "Import failed: ${e.message}" }
                ))
            }
        }
    }

    fun clearStatusMessage() = _uiState.update { it.copy(statusMessage = null) }

    fun showStatusMessage(message: String) = _uiState.update { it.copy(statusMessage = message) }
}

// ─── Screen ───────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportBackup(it) } }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importBackup(it) } }

    LaunchedEffect(uiState.statusMessage) {
        uiState.statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val snoozeOptions = listOf(5, 10, 30, 60)
    val isGlass = LocalIsGlassTheme.current
    val transparentItemColors = ListItemDefaults.colors(containerColor = Color.Transparent)

    GlassBackdrop {
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = if (isGlass) MaterialTheme.colorScheme.surface else Color.Unspecified
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ─── Appearance ────────────────────────────────────────────────────
            SettingsSectionTitle("Appearance")

            SettingsCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Theme", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.label, maxLines = 1, softWrap = false) }
                            )
                        }
                    }

                    Text("Color Palette", style = MaterialTheme.typography.titleSmall)
                    val availablePalettes = remember {
                        ThemePalette.entries.filter {
                            it != ThemePalette.DYNAMIC || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        availablePalettes.forEach { palette ->
                            val swatchColor = when (palette) {
                                ThemePalette.GLASS -> GlassPrimary
                                ThemePalette.OCEAN -> AppPrimary
                                ThemePalette.INDIGO -> IndigoPrimary
                                ThemePalette.COASTAL -> CoastalPrimary
                                ThemePalette.DYNAMIC -> MaterialTheme.colorScheme.tertiary
                            }
                            FilterChip(
                                selected = uiState.themePalette == palette,
                                onClick = { viewModel.setThemePalette(palette) },
                                label = { Text(palette.label, maxLines = 1, softWrap = false) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .background(swatchColor, CircleShape)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ─── Default Notification Mode ─────────────────────────────────────
            SettingsSectionTitle("Defaults")

            SettingsCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Default Reminder Mode", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NotificationMode.entries.forEach { mode ->
                            FilterChip(
                                selected = uiState.defaultNotificationMode == mode,
                                onClick = {
                                    viewModel.setDefaultMode(mode)
                                    if (mode == NotificationMode.ALARM) {
                                        context.requestAlarmReliabilityPermissionsIfNeeded()
                                    }
                                },
                                label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                                leadingIcon = {
                                    Icon(
                                        if (mode == NotificationMode.NOTIFICATION) Icons.Default.Notifications else Icons.Default.Alarm,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
                        }
                    }
                }
            }

            // ─── Snooze Duration ───────────────────────────────────────────────
            var showCustomSnooze by remember { mutableStateOf(false) }
            SettingsCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Default Snooze Duration", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        snoozeOptions.forEach { minutes ->
                            FilterChip(
                                selected = uiState.defaultSnoozeDuration == minutes,
                                onClick = { viewModel.setDefaultSnooze(minutes) },
                                label = {
                                    Text(if (minutes < 60) "${minutes}m" else "1h")
                                }
                            )
                        }
                        FilterChip(
                            selected = uiState.defaultSnoozeDuration !in snoozeOptions,
                            onClick = { showCustomSnooze = true },
                            label = { Text("Custom") }
                        )
                    }
                }
            }

            if (showCustomSnooze) {
                MinutesInputDialog(
                    onDismiss = { showCustomSnooze = false },
                    onConfirm = { minutes ->
                        showCustomSnooze = false
                        viewModel.setDefaultSnooze(minutes)
                    }
                )
            }

            SettingsCard {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Voice language", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Used when you create a reminder by speaking. English (India) is usually best if you speak English on this phone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SpeechLanguages.options.forEach { (tag, label) ->
                            FilterChip(
                                selected = uiState.speechLanguage == tag,
                                onClick = { viewModel.setSpeechLanguage(tag) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ─── Reliability ───────────────────────────────────────────────────
            SettingsSectionTitle("Reliability")

            SettingsCard {
                Column(modifier = Modifier.padding(8.dp)) {
                    ListItem(
                        headlineContent = { Text("Allow Exact Alarms") },
                        supportingContent = { Text("Required so alarms trigger at the exact time set") },
                        leadingContent = { Icon(Icons.Default.Alarm, contentDescription = null) },
                        colors = transparentItemColors,
                        modifier = Modifier.clickable {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                try {
                                    context.startActivity(
                                        Intent(
                                            AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            }
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ListItem(
                        headlineContent = { Text("Disable Battery Optimization") },
                        supportingContent = { Text("Prevents the system from delaying or killing alarms in the background") },
                        leadingContent = { Icon(Icons.Default.BatteryChargingFull, contentDescription = null) },
                        colors = transparentItemColors,
                        modifier = Modifier.clickable {
                            val powerManager = context.getSystemService(PowerManager::class.java)
                            if (powerManager?.isIgnoringBatteryOptimizations(context.packageName) != true) {
                                try {
                                    context.startActivity(
                                        Intent(
                                            AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                } catch (e: Exception) {
                                    e.printStackTrace()
                                }
                            } else {
                                viewModel.showStatusMessage("Battery optimization is already disabled")
                            }
                        }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // ─── Backup / Restore ──────────────────────────────────────────────
            SettingsSectionTitle("Data")

            SettingsCard {
                Column(modifier = Modifier.padding(8.dp)) {
                    ListItem(
                        headlineContent = { Text("Export Backup") },
                        supportingContent = { Text("Save reminders to a JSON file") },
                        leadingContent = { Icon(Icons.Default.Upload, contentDescription = null) },
                        colors = transparentItemColors,
                        modifier = Modifier.clickable {
                            exportLauncher.launch("reminders_backup.json")
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    ListItem(
                        headlineContent = { Text("Import Backup") },
                        supportingContent = { Text("Restore reminders from a JSON file") },
                        leadingContent = { Icon(Icons.Default.Download, contentDescription = null) },
                        colors = transparentItemColors,
                        modifier = Modifier.clickable {
                            importLauncher.launch(arrayOf("application/json"))
                        }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // ─── About ─────────────────────────────────────────────────────────
            SettingsSectionTitle("About")

            SettingsCard {
                ListItem(
                    headlineContent = { Text("Reminder App") },
                    supportingContent = { Text("Version 1.0.0 · Offline-first · No cloud") },
                    leadingContent = { Icon(Icons.Default.Info, contentDescription = null) },
                    colors = transparentItemColors
                )
            }
        }
    }
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val isGlass = LocalIsGlassTheme.current
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isGlass) MaterialTheme.colorScheme.surfaceContainerLowest
            else MaterialTheme.colorScheme.surfaceContainerHigh
        ),
        border = if (isGlass) glassBorder() else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        content()
    }
}

@Composable
private fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(vertical = 4.dp, horizontal = 4.dp)
    )
}
