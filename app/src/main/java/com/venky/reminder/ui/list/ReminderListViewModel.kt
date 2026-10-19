package com.venky.reminder.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.venky.reminder.ReminderApp
import com.venky.reminder.alarm.ReminderEngine
import com.venky.reminder.data.ReminderEntity
import com.venky.reminder.data.ReminderRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Reminders grouped for the list; null until the first load finishes. */
data class ReminderGroups(
    val upcoming: List<ReminderEntity>,
    val paused: List<ReminderEntity>,
    val done: List<ReminderEntity>,
) {
    val isEmpty get() = upcoming.isEmpty() && paused.isEmpty() && done.isEmpty()
}

class ReminderListViewModel(
    repository: ReminderRepository,
    private val engine: ReminderEngine,
) : ViewModel() {
    val groups: StateFlow<ReminderGroups?> = repository.reminders
        .map { all ->
            val byStatus = all.groupBy { it.status }
            ReminderGroups(
                upcoming = byStatus[ReminderStatus.UPCOMING].orEmpty(),
                paused = byStatus[ReminderStatus.PAUSED].orEmpty(),
                done = byStatus[ReminderStatus.DONE].orEmpty().sortedByDescending { it.createdAt },
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setEnabled(reminder: ReminderEntity, enabled: Boolean) {
        viewModelScope.launch { engine.setEnabled(reminder.id, enabled) }
    }

    fun delete(reminder: ReminderEntity) {
        viewModelScope.launch { engine.delete(reminder) }
    }

    fun undoDelete(reminder: ReminderEntity) {
        viewModelScope.launch { engine.undoDelete(reminder) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as ReminderApp
                ReminderListViewModel(app.repository, app.engine)
            }
        }
    }
}
