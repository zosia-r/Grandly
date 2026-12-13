package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.ui.components.TaskConfirmationContent

@Composable
fun ReminderConfirmationScreen(
    reminderId: Long,
    onBackClick: () -> Unit,
    onActionDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RemindersViewModel = hiltViewModel()
) {
    val reminders by viewModel.reminders.collectAsState()
    val reminder = reminders.firstOrNull { it.id == reminderId }

    TaskConfirmationContent(
        title = reminder?.title ?: "",
        timeStr = reminder?.timeStr ?: "",
        allDay = reminder?.allDay ?: false,
        categoryIcon = reminder?.category?.icon ?: ReminderCategory.OTHER.icon,
        categoryColor = reminder?.category?.color ?: ReminderCategory.OTHER.color,
        categoryNameRes = reminder?.category?.displayNameRes ?: ReminderCategory.OTHER.displayNameRes,
        showMarkAsDone = reminder != null,
        isDone = reminder?.isDone ?: false,
        onMarkDone = {
            if (reminder != null) {
                viewModel.toggleTaskDone(reminder.id, reminder.isDone)
                onActionDone()
            }
        },
        onDelete = {
            viewModel.deleteReminder(reminderId)
            onActionDone()
        },
        onCancel = onBackClick,
        modifier = modifier
    )
}
