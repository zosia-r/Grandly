package pl.zpi.seniorassistant.feature.calendar

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.common.AddFormScreen
import pl.zpi.seniorassistant.feature.reminders.ReminderCategory
import java.time.LocalDate
import java.time.LocalDateTime
import pl.zpi.seniorassistant.feature.common.EntryFormSections
import pl.zpi.seniorassistant.feature.common.rememberEntryFormState

private const val ALL_DAY_TIME = "00:00"

private val EVENT_CATEGORIES = listOf(
    ReminderCategory.DOCTOR,
    ReminderCategory.BIRTHDAY,
    ReminderCategory.EVENT
)

@Composable
fun AddEventScreen(
    onBackClick: () -> Unit,
    onEventSaved: () -> Unit,
    initialDate: LocalDate? = null,
    modifier: Modifier = Modifier,
    now: () -> LocalDateTime = { LocalDateTime.now() },
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val pastMessage = stringResource(R.string.error_event_in_past)
    val form = rememberEntryFormState(EVENT_CATEGORIES, initialDate ?: now().toLocalDate())
    val isAllDay = form.category == ReminderCategory.BIRTHDAY
    val titleError = stringResource(R.string.error_title_required)

    AddFormScreen(
        title = stringResource(R.string.title_new_event),
        onBackClick = onBackClick,
        onSaveClick = {
            form.saveIfValid(isAllDay, now()) {
                viewModel.addEvent(
                    title = form.title,
                    category = form.category,
                    timeLabel = if (isAllDay) ALL_DAY_TIME else form.time.label,
                    date = form.date
                )
                onEventSaved()
            }
        },
        errorMessage = when {
            form.showTitleError -> titleError
            form.showPastError -> pastMessage
            else -> null
        },
        modifier = modifier
    ) {
        EntryFormSections(
            state = form,
            categories = EVENT_CATEGORIES,
            minDate = now().toLocalDate(),
            showTime = !isAllDay
        )
    }
}
