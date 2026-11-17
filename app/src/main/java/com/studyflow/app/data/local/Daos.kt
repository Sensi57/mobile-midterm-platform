package com.studyflow.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE deletedAt IS NULL ORDER BY createdAt DESC")
    fun observeActive(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    fun observeDeleted(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM task_dependencies")
    fun observeDependencies(): Flow<List<TaskDependencyEntity>>

    @Query("SELECT * FROM tasks WHERE deletedAt IS NULL")
    suspend fun getActive(): List<TaskEntity>

    @Query("SELECT * FROM task_dependencies")
    suspend fun getDependencies(): List<TaskDependencyEntity>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): TaskEntity?

    /** Prerequisites of [taskId] that are not finished yet (trashed tasks are ignored). */
    @Query(
        """
        SELECT t.* FROM tasks t
        INNER JOIN task_dependencies d ON t.id = d.prerequisiteId
        WHERE d.taskId = :taskId AND t.deletedAt IS NULL AND t.status != 'DONE'
        ORDER BY t.title
        """
    )
    suspend fun getUnfinishedPrerequisites(taskId: Long): List<TaskEntity>

    @Query("SELECT COUNT(*) FROM tasks")
    suspend fun count(): Int

    @Insert
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDependencies(dependencies: List<TaskDependencyEntity>)

    @Query("DELETE FROM task_dependencies WHERE taskId = :taskId")
    suspend fun clearDependencies(taskId: Long)
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM focus_sessions ORDER BY createdAt")
    fun observeAll(): Flow<List<FocusSessionEntity>>

    @Insert
    suspend fun insert(session: FocusSessionEntity): Long

    @Insert
    suspend fun insertAll(sessions: List<FocusSessionEntity>)
}

@Dao
interface ActivityDao {
    @Query("SELECT * FROM activity_log ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<ActivityEntity>>

    @Query("SELECT * FROM activity_log WHERE taskId = :taskId ORDER BY timestamp DESC, id DESC LIMIT :limit")
    fun observeForTask(taskId: Long, limit: Int): Flow<List<ActivityEntity>>

    @Insert
    suspend fun insert(entry: ActivityEntity): Long

    @Insert
    suspend fun insertAll(entries: List<ActivityEntity>)

    @Query("DELETE FROM activity_log")
    suspend fun clear()
}
