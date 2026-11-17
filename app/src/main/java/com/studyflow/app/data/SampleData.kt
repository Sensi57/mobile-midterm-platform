package com.studyflow.app.data

import androidx.room.withTransaction
import com.studyflow.app.data.local.ActivityEntity
import com.studyflow.app.data.local.FocusSessionEntity
import com.studyflow.app.data.local.StudyFlowDatabase
import com.studyflow.app.data.local.TaskDependencyEntity
import com.studyflow.app.data.local.TaskEntity
import java.time.LocalDate

/** Demo content inserted once, when the database file is created for the first time. */
internal object SampleData {

    private const val HOUR = 3_600_000L

    suspend fun populate(database: StudyFlowDatabase) {
        val taskDao = database.taskDao()
        if (taskDao.count() > 0) return

        val now = System.currentTimeMillis()
        val tasks = listOf(
            task(1, "Linear algebra problem set", "Chapters 4-5, exercises 12-30",
                Category.STUDY, Priority.HIGH, 4, 1, TaskStatus.IN_PROGRESS, now - 8 * HOUR),
            task(2, "Read algorithms chapters 5-7", "Sorting, graphs, dynamic programming",
                Category.READING, Priority.HIGH, 2, 0, TaskStatus.TODO, now - 7 * HOUR),
            task(3, "Prepare for algorithms midterm", "Practice problems and past papers",
                Category.EXAM, Priority.HIGH, 6, 0, TaskStatus.TODO, now - 6 * HOUR),
            task(4, "Android midterm project", "Compose UI, navigation, ViewModel, Room",
                Category.PROJECT, Priority.MEDIUM, 5, 2, TaskStatus.IN_PROGRESS, now - 5 * HOUR),
            task(5, "Submit Android project", "Push to GitHub and add screenshots to the README",
                Category.PROJECT, Priority.MEDIUM, 1, 0, TaskStatus.TODO, now - 4 * HOUR),
            task(6, "Plan the week", "",
                Category.PERSONAL, Priority.LOW, 1, 1, TaskStatus.DONE, now - 3 * HOUR),
            task(7, "English essay draft", "Introduction and first two paragraphs",
                Category.STUDY, Priority.LOW, 3, 3, TaskStatus.DONE, now - 2 * HOUR)
        )

        database.withTransaction {
            tasks.forEach { taskDao.insert(it) }
            // "Prepare for the midterm" needs the reading first; submitting needs the project finished.
            taskDao.insertDependencies(
                listOf(
                    TaskDependencyEntity(taskId = 3, prerequisiteId = 2),
                    TaskDependencyEntity(taskId = 5, prerequisiteId = 4)
                )
            )
            database.sessionDao().insertAll(sessions(now))
            database.activityDao().insertAll(
                tasks.map {
                    ActivityEntity(
                        taskId = it.id,
                        taskTitle = it.title,
                        type = ActivityType.CREATED,
                        details = "Task created",
                        timestamp = it.createdAt
                    )
                } + ActivityEntity(
                    taskId = 7,
                    taskTitle = "English essay draft",
                    type = ActivityType.COMPLETED,
                    details = "Marked as done",
                    timestamp = now - HOUR
                )
            )
        }
    }

    private fun task(
        id: Long,
        title: String,
        notes: String,
        category: Category,
        priority: Priority,
        planned: Int,
        completed: Int,
        status: TaskStatus,
        createdAt: Long
    ) = TaskEntity(
        id = id,
        title = title,
        notes = notes,
        category = category,
        priority = priority,
        plannedSessions = planned,
        completedSessions = completed,
        status = status,
        createdAt = createdAt,
        updatedAt = createdAt,
        completedAt = if (status == TaskStatus.DONE) createdAt + HOUR / 2 else null
    )

    private fun sessions(now: Long): List<FocusSessionEntity> {
        val today = LocalDate.now()
        val sessionsPerDay = mapOf(6L to 2, 5L to 3, 4L to 1, 3L to 4, 2L to 2, 1L to 3, 0L to 1)
        return sessionsPerDay.flatMap { (daysAgo, count) ->
            List(count) { index ->
                FocusSessionEntity(
                    taskId = null,
                    minutes = 25,
                    epochDay = today.minusDays(daysAgo).toEpochDay(),
                    createdAt = now - daysAgo * 24 * HOUR + index
                )
            }
        }
    }
}
