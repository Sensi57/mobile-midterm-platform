package com.studyflow.app.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studyflow.app.data.ActionResult
import com.studyflow.app.data.Task
import com.studyflow.app.data.TaskFilter
import com.studyflow.app.data.TaskRepository
import com.studyflow.app.data.TaskStatus
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TasksUiState(
    val isLoading: Boolean = true,
    val tasks: List<Task> = emptyList(),
    val filter: TaskFilter = TaskFilter.ALL,
    val doneCount: Int = 0,
    val inProgressCount: Int = 0,
    val blockedCount: Int = 0,
    val totalCount: Int = 0,
    /** Task waiting for the user to confirm its deletion (drives the confirmation dialog). */
    val pendingDelete: Task? = null
) {
    val progress: Float
        get() = if (totalCount == 0) 0f else doneCount.toFloat() / totalCount
}

sealed interface TasksEvent {
    data class TaskDeleted(val id: Long, val title: String) : TasksEvent
    data class Message(val text: String) : TasksEvent
}

class TasksViewModel(private val repository: TaskRepository) : ViewModel() {

    private val filter = MutableStateFlow(TaskFilter.ALL)
    private val _query = MutableStateFlow("")
    private val pendingDeleteId = MutableStateFlow<Long?>(null)
    private val _events = Channel<TasksEvent>(Channel.BUFFERED)

    val query: StateFlow<String> = _query.asStateFlow()
    val events: Flow<TasksEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<TasksUiState> = combine(
        repository.tasks,
        filter,
        _query,
        pendingDeleteId,
        ::buildState
    ).stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = TasksUiState()
    )

    fun onQueryChange(value: String) = _query.update { value }

    fun onFilterChange(value: TaskFilter) = filter.update { value }

    fun onToggle(id: Long) {
        viewModelScope.launch { reportBlocked(repository.toggleDone(id)) }
    }

    /** Step 1 of deleting: ask for confirmation. */
    fun onDeleteRequested(id: Long) = pendingDeleteId.update { id }

    fun onDeleteDismissed() = pendingDeleteId.update { null }

    /** Step 2 of deleting: the user confirmed, move the task to the trash. */
    fun onDeleteConfirmed() {
        val id = pendingDeleteId.value ?: return
        pendingDeleteId.value = null
        viewModelScope.launch {
            repository.softDelete(id)?.let { _events.send(TasksEvent.TaskDeleted(it.id, it.title)) }
        }
    }

    fun onUndoDelete(id: Long) {
        viewModelScope.launch { repository.restore(id) }
    }

    private suspend fun reportBlocked(result: ActionResult) {
        when (result) {
            is ActionResult.Blocked -> _events.send(
                TasksEvent.Message("Finish first: ${result.prerequisiteTitles.joinToString()}")
            )
            is ActionResult.Invalid -> _events.send(TasksEvent.Message(result.reason))
            ActionResult.Success -> Unit
        }
    }

    private fun buildState(
        tasks: List<Task>,
        filter: TaskFilter,
        query: String,
        pendingDeleteId: Long?
    ): TasksUiState {
        val needle = query.trim()
        val visible = tasks
            .filter { task ->
                when (filter) {
                    TaskFilter.ALL -> true
                    TaskFilter.ACTIVE -> !task.isDone
                    TaskFilter.BLOCKED -> task.isBlocked
                    TaskFilter.DONE -> task.isDone
                }
            }
            .filter { task ->
                needle.isEmpty() ||
                    task.title.contains(needle, ignoreCase = true) ||
                    task.notes.contains(needle, ignoreCase = true)
            }
            .sortedWith(
                compareBy<Task> { it.isDone }
                    .thenBy { it.isBlocked }
                    .thenByDescending { it.status == TaskStatus.IN_PROGRESS }
                    .thenByDescending { it.priority.weight }
                    .thenByDescending { it.createdAt }
            )
        return TasksUiState(
            isLoading = false,
            tasks = visible,
            filter = filter,
            doneCount = tasks.count { it.isDone },
            inProgressCount = tasks.count { it.status == TaskStatus.IN_PROGRESS },
            blockedCount = tasks.count { it.isBlocked },
            totalCount = tasks.size,
            pendingDelete = tasks.firstOrNull { it.id == pendingDeleteId }
        )
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
