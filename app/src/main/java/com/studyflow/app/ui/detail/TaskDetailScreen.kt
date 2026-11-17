package com.studyflow.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studyflow.app.data.ActivityEntry
import com.studyflow.app.data.Task
import com.studyflow.app.data.TaskRef
import com.studyflow.app.data.TaskStatus
import com.studyflow.app.ui.components.CategoryTag
import com.studyflow.app.ui.components.ConfirmDialog
import com.studyflow.app.ui.components.EmptyState
import com.studyflow.app.ui.components.LoadingIndicator
import com.studyflow.app.ui.components.PriorityBadge
import com.studyflow.app.ui.components.SectionTitle
import com.studyflow.app.ui.components.StatusBadge
import com.studyflow.app.ui.components.SurfaceCard
import com.studyflow.app.ui.components.icon
import com.studyflow.app.ui.components.relativeTime
import com.studyflow.app.ui.components.statusColor

private const val SESSION_MINUTES = 25

@Composable
fun TaskDetailRoute(
    viewModel: TaskDetailViewModel,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onEdit: (Long) -> Unit,
    onFocus: (Long) -> Unit,
    onDeleted: (id: Long, title: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TaskDetailEvent.Message -> snackbarHostState.showSnackbar(
                    message = event.text,
                    duration = SnackbarDuration.Short
                )
                is TaskDetailEvent.Deleted -> onDeleted(event.id, event.title)
            }
        }
    }

    TaskDetailScreen(
        state = state,
        onBack = onBack,
        onEdit = { onEdit(viewModel.taskId) },
        onDelete = viewModel::onDeleteRequested,
        onStart = viewModel::onStart,
        onComplete = viewModel::onComplete,
        onBackToTodo = viewModel::onBackToTodo,
        onReopen = viewModel::onReopen,
        onFocus = { onFocus(viewModel.taskId) },
        modifier = modifier
    )

    val task = state.task
    if (state.showDeleteDialog && task != null) {
        ConfirmDialog(
            title = "Delete task?",
            message = "\"${task.title}\" will be moved to the trash. You can restore it from the History tab.",
            confirmLabel = "Delete",
            onConfirm = viewModel::onDeleteConfirmed,
            onDismiss = viewModel::onDeleteDismissed
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskDetailScreen(
    state: TaskDetailUiState,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStart: () -> Unit,
    onComplete: () -> Unit,
    onBackToTodo: () -> Unit,
    onReopen: () -> Unit,
    onFocus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val task = state.task
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Task details",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (task != null) {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit task")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete task")
                }
            }
        }

        when {
            state.isLoading -> LoadingIndicator()
            task == null -> EmptyState(
                icon = Icons.Rounded.SearchOff,
                title = "Task not found",
                message = "It may have been deleted. Check the trash in the History tab."
            )
            else -> {
                SummaryCard(task)
                WorkflowCard(
                    task = task,
                    onStart = onStart,
                    onComplete = onComplete,
                    onBackToTodo = onBackToTodo,
                    onReopen = onReopen,
                    onFocus = onFocus
                )
                PrerequisitesCard(task = task, unlocks = state.unlocks)
                ActivityCard(state.activity)
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SummaryCard(task: Task) {
    SurfaceCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                textDecoration = if (task.isDone) TextDecoration.LineThrough else TextDecoration.None
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StatusBadge(task.status)
                PriorityBadge(task.priority)
                CategoryTag(task.category)
            }
            if (task.notes.isNotBlank()) {
                Text(
                    text = task.notes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Focus sessions",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${task.completedSessions}/${task.plannedSessions} · ${task.completedSessions * SESSION_MINUTES} min",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { task.sessionProgress },
                    modifier = Modifier.fillMaxWidth(),
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WorkflowCard(
    task: Task,
    onStart: () -> Unit,
    onComplete: () -> Unit,
    onBackToTodo: () -> Unit,
    onReopen: () -> Unit,
    onFocus: () -> Unit
) {
    SurfaceCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SectionTitle("Workflow")
            StatusStepper(current = task.status)

            if (task.isBlocked) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Locked until you finish: ${task.blockers.joinToString { it.title }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            when (task.status) {
                TaskStatus.TODO -> {
                    Button(
                        onClick = onStart,
                        enabled = !task.isBlocked,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Start task")
                    }
                }
                TaskStatus.IN_PROGRESS -> {
                    Button(
                        onClick = onComplete,
                        enabled = !task.isBlocked,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Mark as done")
                    }
                    OutlinedButton(
                        onClick = onBackToTodo,
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape
                    ) { Text("Move back to To do") }
                }
                TaskStatus.DONE -> {
                    FilledTonalButton(
                        onClick = onReopen,
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        shape = CircleShape
                    ) {
                        Icon(Icons.Rounded.Replay, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reopen task")
                    }
                }
            }

            if (!task.isDone && !task.isBlocked) {
                OutlinedButton(
                    onClick = onFocus,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape
                ) { Text("Start a focus session") }
            }
        }
    }
}

@Composable
private fun StatusStepper(current: TaskStatus) {
    val steps = TaskStatus.entries
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        steps.forEachIndexed { index, step ->
            val reached = step.ordinal <= current.ordinal
            val color = if (reached) current.statusColor() else MaterialTheme.colorScheme.outlineVariant
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = if (reached) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = step.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (step == current) MaterialTheme.colorScheme.onBackground
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (index < steps.lastIndex) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp, end = 6.dp, top = 11.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { if (step.ordinal < current.ordinal) 1f else 0f },
                        modifier = Modifier.fillMaxWidth(),
                        color = color,
                        trackColor = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PrerequisitesCard(task: Task, unlocks: List<TaskRef>) {
    SurfaceCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SectionTitle("Prerequisites")
            if (task.prerequisites.isEmpty()) {
                Text(
                    text = "No prerequisites. You can start this task any time.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            task.prerequisites.forEach { RefRow(it, doneIcon = Icons.Rounded.CheckCircle) }

            if (unlocks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                SectionTitle("Unlocks")
                unlocks.forEach { RefRow(it, doneIcon = Icons.Rounded.LockOpen) }
            }
        }
    }
}

@Composable
private fun RefRow(ref: TaskRef, doneIcon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = if (ref.isDone) doneIcon else Icons.Rounded.Lock,
            contentDescription = null,
            tint = if (ref.isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = ref.title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textDecoration = if (ref.isDone) TextDecoration.LineThrough else TextDecoration.None
        )
        StatusBadge(ref.status)
    }
}

@Composable
private fun ActivityCard(activity: List<ActivityEntry>) {
    SurfaceCard {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            SectionTitle("History")
            if (activity.isEmpty()) {
                Text(
                    text = "Nothing has happened to this task yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            activity.forEach { entry ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = entry.type.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.details,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = relativeTime(entry.timestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
