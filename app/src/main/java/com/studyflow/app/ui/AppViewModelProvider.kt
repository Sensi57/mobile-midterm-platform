package com.studyflow.app.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.studyflow.app.StudyFlowApplication
import com.studyflow.app.data.TaskRepository
import com.studyflow.app.ui.detail.TaskDetailViewModel
import com.studyflow.app.ui.edit.TaskEditorViewModel
import com.studyflow.app.ui.focus.FocusViewModel
import com.studyflow.app.ui.history.HistoryViewModel
import com.studyflow.app.ui.stats.StatsViewModel
import com.studyflow.app.ui.tasks.TasksViewModel

private fun CreationExtras.repository(): TaskRepository =
    (this[APPLICATION_KEY] as StudyFlowApplication).container.taskRepository

object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer { TasksViewModel(repository()) }
        initializer { FocusViewModel(repository()) }
        initializer { StatsViewModel(repository()) }
        initializer { HistoryViewModel(repository()) }
        initializer { TaskDetailViewModel(createSavedStateHandle(), repository()) }
        initializer { TaskEditorViewModel(createSavedStateHandle(), repository()) }
    }
}
