package com.studyflow.app.data

import androidx.room.withTransaction
import com.studyflow.app.data.local.ActivityEntity
import com.studyflow.app.data.local.FocusSessionEntity
import com.studyflow.app.data.local.StudyFlowDatabase
import com.studyflow.app.data.local.TaskDependencyEntity
import com.studyflow.app.data.local.TaskEntity
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/**
 * Single entry point to the stored data. ViewModels only talk to this class;
 * Room entities never leak into the UI layer.
 */
class TaskRepository(private val database: StudyFlowDatabase) {

    private val taskDao = database.taskDao()
    private val sessionDao = database.sessionDao()
    private val activityDao = database.activityDao()

    /** Active (not trashed) tasks together with their prerequisites. Re-emits on any change. */
    val tasks: Flow<List<Task>> = combine(
        taskDao.observeActive(),
        taskDao.observeDependencies()
    ) { entities, dependencies -> assemble(entities, dependencies) }

    /** Tasks in the trash. */
    val deletedTasks: Flow<List<Task>> = taskDao.observeDeleted()
        .map { list -> list.map { it.toTask() } }

    val sessions: Flow<List<FocusSession>> = sessionDao.observeAll()
        .map { list -> list.map { FocusSession(it.taskId, it.minutes, LocalDate.ofEpochDay(it.epochDay)) } }

    val activity: Flow<List<ActivityEntry>> = activityDao.observeRecent(ACTIVITY_LIMIT)
        .map { list -> list.map { it.toEntry() } }

    fun observeActivity(taskId: Long): Flow<List<ActivityEntry>> =
        activityDao.observeForTask(taskId, TASK_ACTIVITY_LIMIT).map { list -> list.map { it.toEntry() } }

    // ---------------------------------------------------------------- create / update

    suspend fun addTask(draft: TaskDraft): ActionResult = database.withTransaction {
        validate(draft, editingId = null, completedSessions = 0)?.let { return@withTransaction it }
        val now = System.currentTimeMillis()
        val id = taskDao.insert(
            TaskEntity(
                title = draft.title.trim(),
                notes = draft.notes.trim(),
                category = draft.category,
                priority = draft.priority,
                plannedSessions = draft.plannedSessions,
                createdAt = now,
                updatedAt = now
            )
        )
        taskDao.insertDependencies(draft.prerequisiteIds.map { TaskDependencyEntity(id, it) })
        log(id, draft.title.trim(), ActivityType.CREATED, "Task created")
        ActionResult.Success
    }

    suspend fun updateTask(id: Long, draft: TaskDraft): ActionResult = database.withTransaction {
        val current = taskDao.getById(id)?.takeIf { it.deletedAt == null }
            ?: return@withTransaction ActionResult.Invalid("This task no longer exists")
        validate(draft, editingId = id, completedSessions = current.completedSessions)
            ?.let { return@withTransaction it }

        taskDao.clearDependencies(id)
        taskDao.insertDependencies(draft.prerequisiteIds.map { TaskDependencyEntity(id, it) })

        // A task that now waits for an unfinished prerequisite cannot stay started or done.
        val newlyBlocked = taskDao.getUnfinishedPrerequisites(id).isNotEmpty() &&
            current.status != TaskStatus.TODO
        val now = System.currentTimeMillis()
        taskDao.update(
            current.copy(
                title = draft.title.trim(),
                notes = draft.notes.trim(),
                category = draft.category,
                priority = draft.priority,
                plannedSessions = draft.plannedSessions,
                status = if (newlyBlocked) TaskStatus.TODO else current.status,
                completedAt = if (newlyBlocked) null else current.completedAt,
                updatedAt = now
            )
        )
        val details = if (newlyBlocked) "Details updated, moved back to To do (new prerequisite)" else "Details updated"
        log(id, draft.title.trim(), ActivityType.EDITED, details)
        ActionResult.Success
    }

    // ---------------------------------------------------------------- workflow

    /** Moves a task to [target], enforcing the prerequisite rules. */
    suspend fun changeStatus(id: Long, target: TaskStatus): ActionResult = database.withTransaction {
        val current = taskDao.getById(id)?.takeIf { it.deletedAt == null }
            ?: return@withTransaction ActionResult.Invalid("This task no longer exists")
        if (current.status == target) return@withTransaction ActionResult.Success

        if (target != TaskStatus.TODO) {
            val blockers = taskDao.getUnfinishedPrerequisites(id)
            if (blockers.isNotEmpty()) {
                return@withTransaction ActionResult.Blocked(blockers.map { it.title })
            }
        }

        val now = System.currentTimeMillis()
        taskDao.update(
            current.copy(
                status = target,
                completedAt = if (target == TaskStatus.DONE) now else null,
                updatedAt = now
            )
        )
        when {
            target == TaskStatus.DONE -> log(id, current.title, ActivityType.COMPLETED, "Marked as done")
            current.status == TaskStatus.TODO -> log(id, current.title, ActivityType.STARTED, "Work started")
            current.status == TaskStatus.DONE -> log(id, current.title, ActivityType.REOPENED, "Reopened as ${target.label}")
            else -> log(id, current.title, ActivityType.REOPENED, "Moved back to ${target.label}")
        }
        ActionResult.Success
    }

    /** Checkbox behaviour: finish an open task, or reopen a finished one. */
    suspend fun toggleDone(id: Long): ActionResult {
        val current = taskDao.getById(id) ?: return ActionResult.Invalid("This task no longer exists")
        val target = when {
            current.status != TaskStatus.DONE -> TaskStatus.DONE
            current.completedSessions > 0 -> TaskStatus.IN_PROGRESS
            else -> TaskStatus.TODO
        }
        return changeStatus(id, target)
    }

    suspend fun recordSession(taskId: Long?, minutes: Int) {
        database.withTransaction {
            val now = System.currentTimeMillis()
            val task = taskId?.let { taskDao.getById(it) }?.takeIf { it.deletedAt == null }
            sessionDao.insert(
                FocusSessionEntity(
                    taskId = task?.id,
                    minutes = minutes,
                    epochDay = LocalDate.now().toEpochDay(),
                    createdAt = now
                )
            )
            if (task == null) {
                log(null, "Free focus", ActivityType.SESSION, "$minutes min focus session")
            } else {
                val completed = task.completedSessions + 1
                taskDao.update(
                    task.copy(
                        completedSessions = completed,
                        status = if (task.status == TaskStatus.TODO) TaskStatus.IN_PROGRESS else task.status,
                        updatedAt = now
                    )
                )
                log(task.id, task.title, ActivityType.SESSION,
                    "$minutes min focus session ($completed/${task.plannedSessions})")
            }
        }
    }

    // ---------------------------------------------------------------- trash

    /** Moves a task to the trash. Returns a reference to it so the UI can offer "Undo". */
    suspend fun softDelete(id: Long): TaskRef? = database.withTransaction {
        val current = taskDao.getById(id)?.takeIf { it.deletedAt == null } ?: return@withTransaction null
        val now = System.currentTimeMillis()
        taskDao.update(current.copy(deletedAt = now, updatedAt = now))
        log(id, current.title, ActivityType.DELETED, "Moved to trash")
        TaskRef(current.id, current.title, current.status)
    }

    suspend fun restore(id: Long): Boolean = database.withTransaction {
        val current = taskDao.getById(id)?.takeIf { it.deletedAt != null } ?: return@withTransaction false
        taskDao.update(current.copy(deletedAt = null, updatedAt = System.currentTimeMillis()))
        log(id, current.title, ActivityType.RESTORED, "Restored from trash")
        true
    }

    suspend fun deletePermanently(id: Long) {
        database.withTransaction {
            val current = taskDao.getById(id) ?: return@withTransaction
            taskDao.deleteById(id)
            log(null, current.title, ActivityType.PURGED, "Deleted forever")
        }
    }

    suspend fun clearActivity() = activityDao.clear()

    // ---------------------------------------------------------------- internals

    private suspend fun log(taskId: Long?, title: String, type: ActivityType, details: String) {
        activityDao.insert(
            ActivityEntity(
                taskId = taskId,
                taskTitle = title,
                type = type,
                details = details,
                timestamp = System.currentTimeMillis()
            )
        )
    }

    /** Business validation shared by create and edit. Returns null when the draft is acceptable. */
    private suspend fun validate(draft: TaskDraft, editingId: Long?, completedSessions: Int): ActionResult.Invalid? {
        val active = taskDao.getActive()
        val others = active.filter { it.id != editingId }

        TaskRules.validateTitle(draft.title, others.map { it.title })
            ?.let { return ActionResult.Invalid(it) }
        if (draft.notes.length > TaskRules.NOTES_LIMIT) {
            return ActionResult.Invalid("Notes are too long")
        }
        val minSessions = maxOf(TaskRules.MIN_SESSIONS, completedSessions)
        if (draft.plannedSessions < minSessions) {
            return ActionResult.Invalid("Planned sessions can't be lower than $minSessions")
        }
        val activeIds = active.map { it.id }.toSet()
        if (!activeIds.containsAll(draft.prerequisiteIds)) {
            return ActionResult.Invalid("A selected prerequisite no longer exists")
        }
        if (editingId != null) {
            val graph = taskDao.getDependencies()
                .groupBy({ it.taskId }, { it.prerequisiteId })
                .mapValues { it.value.toSet() }
            if (TaskRules.createsCycle(editingId, draft.prerequisiteIds, graph)) {
                return ActionResult.Invalid("Prerequisites can't depend on each other in a loop")
            }
        }
        return null
    }

    private fun assemble(entities: List<TaskEntity>, dependencies: List<TaskDependencyEntity>): List<Task> {
        val byId = entities.associateBy { it.id }
        val prerequisiteIds = dependencies.groupBy({ it.taskId }, { it.prerequisiteId })
        return entities.map { entity ->
            val prerequisites = prerequisiteIds[entity.id].orEmpty()
                .mapNotNull { byId[it] }
                .sortedBy { it.title }
                .map { TaskRef(it.id, it.title, it.status) }
            entity.toTask(prerequisites)
        }
    }

    private fun TaskEntity.toTask(prerequisites: List<TaskRef> = emptyList()) = Task(
        id = id,
        title = title,
        notes = notes,
        category = category,
        priority = priority,
        plannedSessions = plannedSessions,
        completedSessions = completedSessions,
        status = status,
        createdAt = createdAt,
        updatedAt = updatedAt,
        completedAt = completedAt,
        deletedAt = deletedAt,
        prerequisites = prerequisites
    )

    private fun ActivityEntity.toEntry() = ActivityEntry(id, taskId, taskTitle, type, details, timestamp)

    private companion object {
        const val ACTIVITY_LIMIT = 200
        const val TASK_ACTIVITY_LIMIT = 30
    }
}
