package com.studyflow.app.ui.edit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.studyflow.app.data.Category
import com.studyflow.app.data.Priority
import com.studyflow.app.data.TaskRules
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.studyflow.app.ui.components.ChoiceChipRow
import com.studyflow.app.ui.components.icon
import com.studyflow.app.ui.components.LoadingIndicator
import com.studyflow.app.ui.theme.accentColor
import kotlin.math.roundToInt

private const val SESSION_MINUTES = 25

@Composable
fun TaskEditorRoute(
    viewModel: TaskEditorViewModel,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                EditorEvent.Saved, EditorEvent.NotFound -> onClose()
                is EditorEvent.Message -> snackbarHostState.showSnackbar(event.text)
            }
        }
    }

    TaskEditorScreen(
        state = state,
        onTitleChange = viewModel::onTitleChange,
        onNotesChange = viewModel::onNotesChange,
        onCategoryChange = viewModel::onCategoryChange,
        onPriorityChange = viewModel::onPriorityChange,
        onSessionsChange = viewModel::onSessionsChange,
        onPrerequisiteToggle = viewModel::onPrerequisiteToggle,
        onSave = viewModel::onSave,
        onBack = onClose,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    state: EditorUiState,
    onTitleChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onCategoryChange: (Category) -> Unit,
    onPriorityChange: (Priority) -> Unit,
    onSessionsChange: (Int) -> Unit,
    onPrerequisiteToggle: (Long) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (state.isEditing) "Edit task" else "New task",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        if (!state.isLoaded) {
            LoadingIndicator()
            return@Column
        }

        FieldSection(label = "What do you need to do?") {
            OutlinedTextField(
                value = state.title,
                onValueChange = onTitleChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("e.g. Finish calculus homework") },
                singleLine = true,
                isError = state.titleError != null,
                supportingText = {
                    Text(state.titleError ?: "${state.title.length}/${TaskRules.TITLE_LIMIT}")
                },
                shape = MaterialTheme.shapes.medium
            )
        }

        FieldSection(label = "Notes") {
            OutlinedTextField(
                value = state.notes,
                onValueChange = onNotesChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Optional details") },
                minLines = 3,
                maxLines = 4,
                supportingText = { Text("${state.notes.length}/${TaskRules.NOTES_LIMIT}") },
                shape = MaterialTheme.shapes.medium
            )
        }

        FieldSection(label = "Category") {
            ChoiceChipRow(
                options = Category.entries,
                selected = state.category,
                label = { it.label },
                onSelected = onCategoryChange,
                icon = { it.icon }
            )
        }

        FieldSection(label = "Priority") {
            PrioritySelector(selected = state.priority, onSelected = onPriorityChange)
        }

        FieldSection(label = "Focus sessions") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${state.sessions} ${if (state.sessions == 1) "session" else "sessions"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "about ${state.sessions * SESSION_MINUTES} min",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (state.minSessions < state.maxSessions) {
                    Slider(
                        value = state.sessions.toFloat(),
                        onValueChange = { onSessionsChange(it.roundToInt()) },
                        valueRange = state.minSessions.toFloat()..state.maxSessions.toFloat(),
                        steps = (state.maxSessions - state.minSessions - 1).coerceAtLeast(0)
                    )
                }
                if (state.minSessions > TaskRules.MIN_SESSIONS) {
                    Text(
                        text = "At least ${state.minSessions} because that many are already completed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        FieldSection(label = "Finish these first (prerequisites)") {
            if (state.candidates.isEmpty()) {
                Text(
                    text = "No other tasks to depend on yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    state.candidates.forEach { candidate ->
                        val selected = candidate.id in state.prerequisites
                        FilterChip(
                            selected = selected,
                            onClick = { onPrerequisiteToggle(candidate.id) },
                            label = { Text(candidate.title.take(28)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (selected) Icons.Rounded.Check else Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(FilterChipDefaults.IconSize)
                                )
                            },
                            shape = CircleShape
                        )
                    }
                }
                Text(
                    text = "The task stays locked until every selected prerequisite is done.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Button(
            onClick = onSave,
            enabled = !state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
            shape = CircleShape
        ) {
            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (state.isEditing) "Save changes" else "Create task",
                style = MaterialTheme.typography.labelLarge
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

@Composable
private fun FieldSection(
    label: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

@Composable
private fun PrioritySelector(
    selected: Priority,
    onSelected: (Priority) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Priority.entries.forEach { priority ->
            val accent = priority.accentColor()
            val isSelected = priority == selected
            Card(
                onClick = { onSelected(priority) },
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) {
                        accent.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    }
                ),
                border = BorderStroke(
                    width = if (isSelected) 2.dp else 1.dp,
                    color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant
                )
            ) {
                Text(
                    text = priority.label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
