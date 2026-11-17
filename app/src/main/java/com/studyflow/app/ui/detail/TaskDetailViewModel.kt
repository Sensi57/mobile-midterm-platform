package com.studyflow.app.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studyflow.app.data.ActionResult
import com.studyflow.app.data.ActivityEntry
import com.studyflow.app.data.Task
import com.studyflow.app.data.TaskRef
import com.studyflow.app.data.TaskRepository
import com.studyflow.app.data.TaskStatus
import com.studyflow.app.ui.navigation.Routes
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TaskDetailUiState(
    val isLoading: Boolean = true,
    val task: Task? = null,
    /** Tasks that wait for this one to be finished. */
    val unlocks: List<TaskRef> = emptyList(),
    val activity: List<ActivityEntry> = emptyList(),
    val showDeleteDialog: Boolean = false
)

sealed interface TaskDetailEvent {
    data class Message(val text: String) : TaskDetailEvent
    data class Deleted(val id: Long, val title: String) : TaskDetailEvent
}

class TaskDetailViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: TaskRepository
) : ViewModel() {

    val taskId: Long = checkNotNull(savedStateHandle.get<Long>(Routes.ARG_TASK_ID))

    private val showDeleteDialog = MutableStateFlow(false)
    private val _events = Channel<TaskDetailEvent>(Channel.BUFFERED)

    val events: Flow<TaskDetailEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<TaskDetailUiState> = combine(
        repository.tasks,
        repository.observeActivity(taskId),
        showDeleteDialog
    ) { tasks, activity, dialog ->
        TaskDetailUiState(
            isLoading = false,
            task = tasks.firstOrNull { it.id == taskId },
            unlocks = tasks.filter { other -> other.prerequisites.any { it.id == taskId } }.map { it.toRef() },
            activity = activity,
            showDeleteDialog = dialog
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = TaskDetailUiState()
    )

    fun onStart() = changeStatus(TaskStatus.IN_PROGRESS)

    fun onComplete() = changeStatus(TaskStatus.DONE)

    fun onBackToTodo() = changeStatus(TaskStatus.TODO)

    fun onReopen() {
        val hasSessions = (uiState.value.task?.completedSessions ?: 0) > 0
        changeStatus(if (hasSessions) TaskStatus.IN_PROGRESS else TaskStatus.TODO)
    }

    fun onDeleteRequested() {
        showDeleteDialog.value = true
    }

    fun onDeleteDismissed() {
        showDeleteDialog.value = false
    }

    fun onDeleteConfirmed() {
        showDeleteDialog.value = false
        viewModelScope.launch {
            val deleted = repository.softDelete(taskId)
            if (deleted != null) _events.send(TaskDetailEvent.Deleted(deleted.id, deleted.title))
        }
    }

    private fun changeStatus(target: TaskStatus) {
        viewModelScope.launch {
            when (val result = repository.changeStatus(taskId, target)) {
                is ActionResult.Blocked -> _events.send(
                    TaskDetailEvent.Message("Finish first: ${result.prerequisiteTitles.joinToString()}")
                )
                is ActionResult.Invalid -> _events.send(TaskDetailEvent.Message(result.reason))
                ActionResult.Success -> Unit
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
