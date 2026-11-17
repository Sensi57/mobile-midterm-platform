package com.studyflow.app.ui.edit

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.studyflow.app.data.ActionResult
import com.studyflow.app.data.Category
import com.studyflow.app.data.Priority
import com.studyflow.app.data.TaskDraft
import com.studyflow.app.data.TaskRef
import com.studyflow.app.data.TaskRepository
import com.studyflow.app.data.TaskRules
import com.studyflow.app.ui.navigation.Routes
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Raw values of the form fields. */
private data class FormState(
    val loaded: Boolean = false,
    val title: String = "",
    val notes: String = "",
    val category: Category = Category.STUDY,
    val priority: Priority = Priority.MEDIUM,
    val sessions: Int = DEFAULT_SESSIONS,
    val prerequisites: Set<Long> = emptySet(),
    val completedSessions: Int = 0,
    val showErrors: Boolean = false,
    val saving: Boolean = false
)

data class EditorUiState(
    val isLoaded: Boolean = false,
    val isEditing: Boolean = false,
    val title: String = "",
    val notes: String = "",
    val category: Category = Category.STUDY,
    val priority: Priority = Priority.MEDIUM,
    val sessions: Int = DEFAULT_SESSIONS,
    val minSessions: Int = TaskRules.MIN_SESSIONS,
    val maxSessions: Int = TaskRules.MAX_SESSIONS,
    val prerequisites: Set<Long> = emptySet(),
    /** Tasks that may be chosen as prerequisites (no self reference, no dependency loops). */
    val candidates: List<TaskRef> = emptyList(),
    val titleError: String? = null,
    val isSaving: Boolean = false
)

sealed interface EditorEvent {
    data object Saved : EditorEvent
    data object NotFound : EditorEvent
    data class Message(val text: String) : EditorEvent
}

private const val DEFAULT_SESSIONS = 2

class TaskEditorViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: TaskRepository
) : ViewModel() {

    private val editingId: Long? = savedStateHandle.get<Long>(Routes.ARG_TASK_ID)
        ?.takeIf { it != Routes.NO_TASK }

    private val form = MutableStateFlow(FormState(loaded = editingId == null))
    private val _events = Channel<EditorEvent>(Channel.BUFFERED)

    val events: Flow<EditorEvent> = _events.receiveAsFlow()

    val uiState: StateFlow<EditorUiState> = combine(form, repository.tasks) { form, tasks ->
        val others = tasks.filter { it.id != editingId }
        val blockedIds = editingId?.let { id ->
            val graph = tasks.associate { task -> task.id to task.prerequisites.map { it.id }.toSet() }
            TaskRules.transitiveDependents(id, graph)
        }.orEmpty()
        val candidates = others
            .filter { it.id !in blockedIds && (!it.isDone || it.id in form.prerequisites) }
            .sortedBy { it.title }
            .map { it.toRef() }

        val titleError = TaskRules.validateTitle(form.title, others.map { it.title })
        val minSessions = maxOf(TaskRules.MIN_SESSIONS, form.completedSessions)
        EditorUiState(
            isLoaded = form.loaded,
            isEditing = editingId != null,
            title = form.title,
            notes = form.notes,
            category = form.category,
            priority = form.priority,
            sessions = form.sessions,
            minSessions = minSessions,
            maxSessions = maxOf(TaskRules.MAX_SESSIONS, minSessions),
            prerequisites = form.prerequisites,
            candidates = candidates,
            // Blank titles are only reported after the user tried to save.
            titleError = titleError?.takeIf { form.showErrors || form.title.isNotBlank() },
            isSaving = form.saving
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = EditorUiState(isEditing = editingId != null, isLoaded = editingId == null)
    )

    init {
        if (editingId != null) {
            viewModelScope.launch {
                val task = repository.tasks.first().firstOrNull { it.id == editingId }
                if (task == null) {
                    _events.send(EditorEvent.NotFound)
                } else {
                    form.value = FormState(
                        loaded = true,
                        title = task.title,
                        notes = task.notes,
                        category = task.category,
                        priority = task.priority,
                        sessions = task.plannedSessions,
                        prerequisites = task.prerequisites.map { it.id }.toSet(),
                        completedSessions = task.completedSessions
                    )
                }
            }
        }
    }

    fun onTitleChange(value: String) = form.update { it.copy(title = value.take(TaskRules.TITLE_LIMIT)) }

    fun onNotesChange(value: String) = form.update { it.copy(notes = value.take(TaskRules.NOTES_LIMIT)) }

    fun onCategoryChange(value: Category) = form.update { it.copy(category = value) }

    fun onPriorityChange(value: Priority) = form.update { it.copy(priority = value) }

    fun onSessionsChange(value: Int) = form.update {
        val min = maxOf(TaskRules.MIN_SESSIONS, it.completedSessions)
        it.copy(sessions = value.coerceIn(min, maxOf(TaskRules.MAX_SESSIONS, min)))
    }

    fun onPrerequisiteToggle(id: Long) = form.update {
        it.copy(prerequisites = if (id in it.prerequisites) it.prerequisites - id else it.prerequisites + id)
    }

    fun onSave() {
        val state = uiState.value
        if (!state.isLoaded || state.isSaving) return
        if (state.titleError != null || TaskRules.validateTitle(state.title, emptyList()) != null) {
            form.update { it.copy(showErrors = true) }
            return
        }
        val draft = TaskDraft(
            title = state.title.trim(),
            notes = state.notes.trim(),
            category = state.category,
            priority = state.priority,
            plannedSessions = state.sessions,
            prerequisiteIds = state.prerequisites
        )
        form.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = if (editingId == null) {
                repository.addTask(draft)
            } else {
                repository.updateTask(editingId, draft)
            }
            when (result) {
                ActionResult.Success -> _events.send(EditorEvent.Saved)
                is ActionResult.Invalid -> {
                    form.update { it.copy(saving = false, showErrors = true) }
                    _events.send(EditorEvent.Message(result.reason))
                }
                is ActionResult.Blocked -> form.update { it.copy(saving = false) }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
