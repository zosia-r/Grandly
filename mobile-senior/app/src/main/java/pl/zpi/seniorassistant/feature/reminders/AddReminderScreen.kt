package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.components.AddFormScreen
import pl.zpi.seniorassistant.ui.components.FormSection
import pl.zpi.seniorassistant.ui.components.EntryFormSections
import pl.zpi.seniorassistant.ui.components.rememberEntryFormState
import pl.zpi.seniorassistant.ui.theme.seniorColors
import java.time.LocalDateTime

private val REMINDER_CATEGORIES = listOf(
    ReminderCategory.MEDICATION,
    ReminderCategory.MEASUREMENT,
    ReminderCategory.OTHER
)

@Composable
fun AddReminderScreen(
    onBackClick: () -> Unit,
    onReminderSaved: () -> Unit,
    modifier: Modifier = Modifier,
    now: () -> LocalDateTime = { LocalDateTime.now() },
    viewModel: RemindersViewModel = hiltViewModel()
) {
    val titleErrorMessage = stringResource(R.string.error_title_required)
    val pastMessage = stringResource(R.string.error_reminder_in_past)
    val form = rememberEntryFormState(REMINDER_CATEGORIES, now().toLocalDate())
    var selectedRecurrence by remember { mutableStateOf(RecurrenceType.ONCE) }

    AddFormScreen(
        title = stringResource(R.string.title_new_reminder),
        onBackClick = onBackClick,
        onSaveClick = {
            form.saveIfValid(allDay = false, now = now()) {
                viewModel.addReminder(
                    title = form.title,
                    category = form.category,
                    timeLabel = form.time.label,
                    recurrence = selectedRecurrence,
                    date = form.date
                )
                onReminderSaved()
            }
        },
        errorMessage = when {
            form.showTitleError -> titleErrorMessage
            form.showPastError -> pastMessage
            else -> null
        },
        modifier = modifier
    ) {
        EntryFormSections(
            state = form,
            categories = REMINDER_CATEGORIES,
            minDate = now().toLocalDate()
        )

        FormSection(title = stringResource(R.string.section_recurrence)) {
            RecurrencePicker(
                selected = selectedRecurrence,
                onSelect = { selectedRecurrence = it }
            )
        }
    }
}

@Composable
private fun RecurrencePicker(
    selected: RecurrenceType,
    onSelect: (RecurrenceType) -> Unit
) {
    val isLargeText = LocalDensity.current.fontScale > 1.3f

    if (isLargeText) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RecurrenceType.entries.forEach { recurrence ->
                RecurrenceButton(
                    recurrence = recurrence,
                    isSelected = selected == recurrence,
                    onSelect = onSelect,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RecurrenceType.entries.forEach { recurrence ->
                RecurrenceButton(
                    recurrence = recurrence,
                    isSelected = selected == recurrence,
                    onSelect = onSelect,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun RecurrenceButton(
    recurrence: RecurrenceType,
    isSelected: Boolean,
    onSelect: (RecurrenceType) -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = { onSelect(recurrence) },
        modifier = modifier
            .heightIn(min = 56.dp)
            .semantics { selected = isSelected },
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isSelected) MaterialTheme.seniorColors.green.soft else Color.Transparent
        ),
        border = BorderStroke(
            2.dp,
            if (isSelected) MaterialTheme.seniorColors.green.strong else MaterialTheme.colorScheme.outline
        )
    ) {
        Text(
            text = stringResource(recurrence.displayNameRes),
            color = if (isSelected) MaterialTheme.seniorColors.green.strong else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            fontSize = 16.sp
        )
    }
}
