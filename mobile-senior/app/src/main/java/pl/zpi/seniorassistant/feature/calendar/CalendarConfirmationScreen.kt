package pl.zpi.seniorassistant.feature.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.feature.common.TaskConfirmationContent
import pl.zpi.seniorassistant.feature.reminders.ReminderCategory
import java.time.LocalDate

@Composable
fun CalendarConfirmationScreen(
    eventId: Long,
    onBackClick: () -> Unit,
    onActionDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val eventFlow = remember(eventId) { viewModel.getEvent(eventId) }
    val event by eventFlow.collectAsState()

    val isToday = event?.date == LocalDate.now()
    val category = if (event != null) ReminderCategory.fromName(event!!.categoryName) else ReminderCategory.EVENT

    TaskConfirmationContent(
        title = event?.title ?: "",
        timeStr = event?.timeStr ?: "",
        allDay = event?.allDay ?: false,
        categoryIcon = category.icon,
        categoryColor = category.color,
        categoryNameRes = category.displayNameRes,
        showMarkAsDone = isToday,
        isDone = false,
        onMarkDone = {
            viewModel.markEventDone(eventId)
            onActionDone()
        },
        onDelete = {
            viewModel.deleteEvent(eventId)
            onActionDone()
        },
        onCancel = onBackClick,
        modifier = modifier
    )
}
