package com.studyflow.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studyflow.app.data.ActivityEntry
import com.studyflow.app.data.Task
import com.studyflow.app.data.TaskRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HistoryTab(val label: String) {
    ACTIVITY("Activity"),
    TRASH("Trash")
}

enum class HistoryDialog { NONE, CLEAR_LOG, PURGE_TASK }

data class HistoryUiState(
    val isLoading: Boolean = true,
    val tab: HistoryTab = HistoryTab.ACTIVITY,
    val activity: List<ActivityEntry> = emptyList(),
    val trash: List<Task> = emptyList(),
    val dialog: HistoryDialog = HistoryDialog.NONE,
    val taskToPurge: Task? = null
)

sealed interface HistoryEvent {
    data class Message(val text: String) : HistoryEvent
}

private data class DialogState(val dialog: HistoryDialog = HistoryDialog.NONE, val taskId: Long? = null)

class HistoryViewModel(private val repository: TaskRepository) : ViewModel() {

    private val tab = MutableStateFlow(HistoryTab.ACTIVITY)
    private val dialog = MutableStateFlow(DialogState())
    private val _events = Channel<HistoryEvent>(Channel.BUFFERED)

    val events: Flow<HistoryEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<HistoryUiState> = combine(
        tab,
        repository.activity,
        repository.deletedTasks,
        dialog
    ) { tab, activity, trash, dialog ->
        HistoryUiState(
            isLoading = false,
            tab = tab,
            activity = activity,
            trash = trash,
            dialog = dialog.dialog,
            taskToPurge = trash.firstOrNull { it.id == dialog.taskId }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = HistoryUiState()
    )

    fun onTabChange(value: HistoryTab) = tab.update { value }

    fun onRestore(task: Task) {
        viewModelScope.launch {
            if (repository.restore(task.id)) {
                _events.send(HistoryEvent.Message("\"${task.title}\" restored"))
            }
        }
    }

    fun onPurgeRequested(task: Task) = dialog.update { DialogState(HistoryDialog.PURGE_TASK, task.id) }

    fun onClearLogRequested() = dialog.update { DialogState(HistoryDialog.CLEAR_LOG) }

    fun onDialogDismissed() = dialog.update { DialogState() }

    fun onPurgeConfirmed() {
        val id = dialog.value.taskId ?: return
        dialog.value = DialogState()
        viewModelScope.launch {
            repository.deletePermanently(id)
            _events.send(HistoryEvent.Message("Task deleted forever"))
        }
    }

    fun onClearLogConfirmed() {
        dialog.value = DialogState()
        viewModelScope.launch {
            repository.clearActivity()
            _events.send(HistoryEvent.Message("Activity log cleared"))
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
