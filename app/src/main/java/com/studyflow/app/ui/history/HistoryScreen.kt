package com.studyflow.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studyflow.app.data.ActivityEntry
import com.studyflow.app.data.Task
import com.studyflow.app.ui.components.ChoiceChipRow
import com.studyflow.app.ui.components.ConfirmDialog
import com.studyflow.app.ui.components.EmptyState
import com.studyflow.app.ui.components.LoadingIndicator
import com.studyflow.app.ui.components.ScreenHeader
import com.studyflow.app.ui.components.SurfaceCard
import com.studyflow.app.ui.components.icon
import com.studyflow.app.ui.components.relativeTime

@Composable
fun HistoryRoute(
    viewModel: HistoryViewModel,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is HistoryEvent.Message -> snackbarHostState.showSnackbar(
                    message = event.text,
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    HistoryScreen(
        state = state,
        onTabChange = viewModel::onTabChange,
        onRestore = viewModel::onRestore,
        onPurge = viewModel::onPurgeRequested,
        onClearLog = viewModel::onClearLogRequested,
        modifier = modifier
    )

    when (state.dialog) {
        HistoryDialog.PURGE_TASK -> state.taskToPurge?.let { task ->
            ConfirmDialog(
                title = "Delete forever?",
                message = "\"${task.title}\" and its prerequisite links will be permanently removed. This can't be undone.",
                confirmLabel = "Delete forever",
                onConfirm = viewModel::onPurgeConfirmed,
                onDismiss = viewModel::onDialogDismissed,
                icon = Icons.Rounded.DeleteForever
            )
        }
        HistoryDialog.CLEAR_LOG -> ConfirmDialog(
            title = "Clear activity log?",
            message = "All recorded activity will be removed. Your tasks are not affected.",
            confirmLabel = "Clear",
            onConfirm = viewModel::onClearLogConfirmed,
            onDismiss = viewModel::onDialogDismissed,
            icon = Icons.Rounded.DeleteSweep
        )
        HistoryDialog.NONE -> Unit
    }
}

@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onTabChange: (HistoryTab) -> Unit,
    onRestore: (Task) -> Unit,
    onPurge: (Task) -> Unit,
    onClearLog: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "header") {
            ScreenHeader(
                title = "History",
                subtitle = "Everything that happened, and what you can bring back."
            )
        }
        item(key = "tabs") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChoiceChipRow(
                    options = HistoryTab.entries,
                    selected = state.tab,
                    label = {
                        if (it == HistoryTab.TRASH && state.trash.isNotEmpty()) {
                            "${it.label} (${state.trash.size})"
                        } else {
                            it.label
                        }
                    },
                    onSelected = onTabChange
                )
                if (state.tab == HistoryTab.ACTIVITY && state.activity.isNotEmpty()) {
                    IconButton(onClick = onClearLog) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear activity log")
                    }
                }
            }
        }

        if (state.isLoading) {
            item(key = "loading") { LoadingIndicator() }
        } else when (state.tab) {
            HistoryTab.ACTIVITY -> {
                if (state.activity.isEmpty()) {
                    item(key = "empty-activity") {
                        EmptyState(
                            icon = Icons.Rounded.History,
                            title = "No activity yet",
                            message = "Creating, finishing and deleting tasks will show up here."
                        )
                    }
                }
                items(items = state.activity, key = { "activity-${it.id}" }) { entry ->
                    ActivityRow(entry)
                }
            }
            HistoryTab.TRASH -> {
                if (state.trash.isEmpty()) {
                    item(key = "empty-trash") {
                        EmptyState(
                            icon = Icons.Rounded.RestoreFromTrash,
                            title = "Trash is empty",
                            message = "Deleted tasks stay here until you remove them for good."
                        )
                    }
                }
                items(items = state.trash, key = { "trash-${it.id}" }) { task ->
                    TrashRow(task = task, onRestore = { onRestore(task) }, onPurge = { onPurge(task) })
                }
            }
        }
    }
}

@Composable
private fun ActivityRow(entry: ActivityEntry) {
    SurfaceCard {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = entry.type.icon,
                contentDescription = entry.type.label,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.taskTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.details,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = relativeTime(entry.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TrashRow(task: Task, onRestore: () -> Unit, onPurge: () -> Unit) {
    SurfaceCard {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "Deleted ${task.deletedAt?.let(::relativeTime) ?: ""}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onPurge) {
                    Text("Delete forever", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onRestore) {
                    Icon(Icons.Rounded.RestoreFromTrash, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Restore")
                }
            }
        }
    }
}
