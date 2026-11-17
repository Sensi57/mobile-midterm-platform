package com.studyflow.app.data

/**
 * Pure business rules for the task workflow. Kept free of Android and Room
 * classes so they are trivial to reason about and to unit test.
 */
object TaskRules {
    const val TITLE_MIN = 3
    const val TITLE_LIMIT = 60
    const val NOTES_LIMIT = 160
    const val MIN_SESSIONS = 1
    const val MAX_SESSIONS = 8

    /** Returns an error message for an invalid title, or null when the title is fine. */
    fun validateTitle(title: String, otherTitles: Collection<String>): String? {
        val trimmed = title.trim()
        return when {
            trimmed.isEmpty() -> "Title can't be empty"
            trimmed.length < TITLE_MIN -> "Use at least $TITLE_MIN characters"
            otherTitles.any { it.trim().equals(trimmed, ignoreCase = true) } ->
                "A task with this title already exists"
            else -> null
        }
    }

    /**
     * All tasks that directly or indirectly require [taskId].
     * [prerequisites] maps a task id to the ids it depends on.
     */
    fun transitiveDependents(taskId: Long, prerequisites: Map<Long, Set<Long>>): Set<Long> {
        val result = mutableSetOf<Long>()
        val queue = ArrayDeque<Long>()
        queue.add(taskId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            for ((candidate, required) in prerequisites) {
                if (current in required && result.add(candidate)) queue.add(candidate)
            }
        }
        return result
    }

    /** True when making [taskId] depend on [newPrerequisites] would create a dependency cycle. */
    fun createsCycle(
        taskId: Long,
        newPrerequisites: Set<Long>,
        prerequisites: Map<Long, Set<Long>>
    ): Boolean {
        if (taskId in newPrerequisites) return true
        val dependents = transitiveDependents(taskId, prerequisites)
        return newPrerequisites.any { it in dependents }
    }
}
