package com.reminderapp.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.reminderapp.data.repository.ReminderRepository
import com.reminderapp.domain.model.Reminder
import com.reminderapp.domain.model.RecurrenceType
import com.reminderapp.domain.model.ReminderStatus
import com.reminderapp.scheduler.ReminderScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject

data class HomeUiState(
    val upcomingReminders: List<Reminder> = emptyList(),
    val completedReminders: List<Reminder> = emptyList(),
    val missedReminders: List<Reminder> = emptyList(),
    val completedCount: Int = 0,
    val missedCount: Int = 0,
    val isLoading: Boolean = true,
    val isCompletedExpanded: Boolean = false,
    val isMissedExpanded: Boolean = false,
    val currentTime: LocalDateTime = LocalDateTime.now()
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: ReminderRepository,
    private val scheduler: ReminderScheduler
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _currentTime = MutableStateFlow(LocalDateTime.now())

    init {
        observeReminders()
        startClockTicker()
    }

    private fun startClockTicker() {
        viewModelScope.launch {
            while (true) {
                refreshNow()
                delay(30_000L)
            }
        }
    }

    fun refreshNow() {
        val now = LocalDateTime.now()
        _currentTime.value = now
        _uiState.update { it.copy(currentTime = now) }
        markOverdueAsMissed(now)
    }

    private fun observeReminders() {
        combine(
            _currentTime.flatMapLatest { now -> repository.getAllUpcomingReminders(now) },
            repository.getCompletedReminders(),
            repository.getMissedReminders(),
            repository.getCompletedCount(),
            repository.getMissedCount()
        ) { upcoming, completed, missed, completedCount, missedCount ->
            _uiState.update { state ->
                state.copy(
                    upcomingReminders = upcoming,
                    completedReminders = completed,
                    missedReminders = missed,
                    completedCount = completedCount,
                    missedCount = missedCount,
                    isLoading = false
                )
            }
        }.launchIn(viewModelScope)
    }

    private fun markOverdueAsMissed(now: LocalDateTime = LocalDateTime.now()) {
        viewModelScope.launch {
            val overdue = repository.getOverdueReminders(now)
            overdue.forEach { reminder ->
                if (reminder.recurrenceType == RecurrenceType.NONE) {
                    repository.updateStatus(reminder.id, ReminderStatus.MISSED)
                } else {
                    // Marking a recurring reminder MISSED would end the whole series (only
                    // ACTIVE reminders get rescheduled). Move it on to its next occurrence.
                    scheduler.rescheduleRecurring(reminder)
                }
            }
        }
    }

    fun toggleCompletedExpanded() {
        _uiState.update { it.copy(isCompletedExpanded = !it.isCompletedExpanded) }
    }

    fun toggleMissedExpanded() {
        _uiState.update { it.copy(isMissedExpanded = !it.isMissedExpanded) }
    }

    fun markComplete(reminderId: Long) {
        viewModelScope.launch {
            repository.updateStatus(reminderId, ReminderStatus.COMPLETED)
            scheduler.cancel(reminderId)
            // Reschedule if recurring
            val reminder = repository.getReminderById(reminderId)
            reminder?.let { scheduler.rescheduleRecurring(it) }
        }
    }

    fun deleteReminder(reminderId: Long) {
        viewModelScope.launch {
            scheduler.cancel(reminderId)
            repository.deleteReminder(reminderId)
        }
    }

    fun snoozeReminder(reminderId: Long, minutes: Int) {
        viewModelScope.launch {
            scheduler.snooze(reminderId, minutes)
        }
    }

    fun snoozeReminder(reminderId: Long, dateTime: LocalDateTime) {
        viewModelScope.launch {
            scheduler.snooze(reminderId, dateTime)
        }
    }
}
