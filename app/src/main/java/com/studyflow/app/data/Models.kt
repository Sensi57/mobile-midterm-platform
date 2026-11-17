package com.studyflow.app.data

import java.time.LocalDate

enum class Priority(val label: String, val weight: Int) {
    LOW("Low", 1),
    MEDIUM("Medium", 2),
    HIGH("High", 3)
}

enum class Category(val label: String) {
    STUDY("Study"),
    EXAM("Exam"),
    PROJECT("Project"),
    READING("Reading"),
    PERSONAL("Personal")
}

/** Workflow of a task: TODO -> IN_PROGRESS -> DONE (and back when a task is reopened). */
enum class TaskStatus(val label: String) {
    TODO("To do"),
    IN_PROGRESS("In progress"),
    DONE("Done")
}

enum class TaskFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    BLOCKED("Blocked"),
    DONE("Done")
}

enum class ActivityType(val label: String) {
    CREATED("Created"),
    EDITED("Edited"),
    STARTED("Started"),
    COMPLETED("Completed"),
    REOPENED("Reopened"),
    SESSION("Focus session"),
    DELETED("Moved to trash"),
    RESTORED("Restored"),
    PURGED("Deleted forever")
}

/** Light-weight reference to another task (used for prerequisites and dependents). */
data class TaskRef(
    val id: Long,
    val title: String,
    val status: TaskStatus
) {
    val isDone: Boolean get() = status == TaskStatus.DONE
}

data class Task(
    val id: Long,
    val title: String,
    val notes: String,
    val category: Category,
    val priority: Priority,
    val plannedSessions: Int,
    val completedSessions: Int = 0,
    val status: TaskStatus = TaskStatus.TODO,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = createdAt,
    val completedAt: Long? = null,
    val deletedAt: Long? = null,
    val prerequisites: List<TaskRef> = emptyList()
) {
    val isDone: Boolean get() = status == TaskStatus.DONE

    /** Prerequisites that still have to be finished before this task can be started or completed. */
    val blockers: List<TaskRef> get() = prerequisites.filterNot { it.isDone }

    val isBlocked: Boolean get() = !isDone && blockers.isNotEmpty()

    val sessionProgress: Float
        get() = if (plannedSessions == 0) 0f else (completedSessions.toFloat() / plannedSessions).coerceIn(0f, 1f)

    fun toRef() = TaskRef(id, title, status)
}

data class TaskDraft(
    val title: String,
    val notes: String,
    val category: Category,
    val priority: Priority,
    val plannedSessions: Int,
    val prerequisiteIds: Set<Long> = emptySet()
)

data class FocusSession(
    val taskId: Long?,
    val minutes: Int,
    val date: LocalDate
)

data class ActivityEntry(
    val id: Long,
    val taskId: Long?,
    val taskTitle: String,
    val type: ActivityType,
    val details: String,
    val timestamp: Long
)

/** Result of a repository action that can be rejected by the business rules. */
sealed interface ActionResult {
    data object Success : ActionResult
    data class Blocked(val prerequisiteTitles: List<String>) : ActionResult
    data class Invalid(val reason: String) : ActionResult
}
