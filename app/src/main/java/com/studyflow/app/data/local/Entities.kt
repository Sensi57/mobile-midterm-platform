package com.studyflow.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.studyflow.app.data.ActivityType
import com.studyflow.app.data.Category
import com.studyflow.app.data.Priority
import com.studyflow.app.data.TaskStatus

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String,
    val category: Category,
    val priority: Priority,
    val plannedSessions: Int,
    val completedSessions: Int = 0,
    val status: TaskStatus = TaskStatus.TODO,
    val createdAt: Long,
    val updatedAt: Long,
    val completedAt: Long? = null,
    /** Soft delete marker: a non-null value means the task lives in the trash. */
    val deletedAt: Long? = null
)

/** "[taskId] requires [prerequisiteId] to be done first". */
@Entity(
    tableName = "task_dependencies",
    primaryKeys = ["taskId", "prerequisiteId"],
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["prerequisiteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("prerequisiteId")]
)
data class TaskDependencyEntity(
    val taskId: Long,
    val prerequisiteId: Long
)

@Entity(
    tableName = "focus_sessions",
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("taskId")]
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long?,
    val minutes: Int,
    val epochDay: Long,
    val createdAt: Long
)

/** Append-only history. Deliberately has no foreign key so it outlives deleted tasks. */
@Entity(tableName = "activity_log", indices = [Index("taskId")])
data class ActivityEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val taskId: Long?,
    val taskTitle: String,
    val type: ActivityType,
    val details: String,
    val timestamp: Long
)
