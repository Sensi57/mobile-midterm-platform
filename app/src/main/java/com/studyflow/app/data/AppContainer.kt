package com.studyflow.app.data

import android.content.Context
import com.studyflow.app.data.local.StudyFlowDatabase

/** Manual dependency container: owns the database and the repository. */
class AppContainer(context: Context) {
    private val database: StudyFlowDatabase by lazy { StudyFlowDatabase.create(context) }

    val taskRepository: TaskRepository by lazy { TaskRepository(database) }
}
