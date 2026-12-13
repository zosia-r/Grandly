package pl.zpi.seniorassistant.feature.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.components.AddFormScreen
import pl.zpi.seniorassistant.ui.components.ReminderCategory
import java.time.LocalDate
import java.time.LocalDateTime
import pl.zpi.seniorassistant.ui.components.EntryFormSections
import pl.zpi.seniorassistant.ui.components.rememberEntryFormState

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
    val birthdayTodayMessage = stringResource(R.string.error_birthday_today)
    val form = rememberEntryFormState(EVENT_CATEGORIES, initialDate ?: now().toLocalDate())
    val isAllDay = form.category == ReminderCategory.BIRTHDAY
    val titleError = stringResource(R.string.error_title_required)
    val today = now().toLocalDate()
    var showBirthdayTodayError by remember { mutableStateOf(false) }

    LaunchedEffect(form.date, form.category) {
        showBirthdayTodayError = false
    }

    AddFormScreen(
        title = stringResource(R.string.title_new_event),
        onBackClick = onBackClick,
        onSaveClick = {
            val birthdayNotInFuture = isAllDay && !form.date.isAfter(now().toLocalDate())
            showBirthdayTodayError = birthdayNotInFuture
            if (birthdayNotInFuture) {
                form.showTitleError = form.title.isBlank()
            } else {
                form.saveIfValid(isAllDay, now()) {
                    viewModel.addEvent(
                        title = form.title,
                        category = form.category,
                        timeLabel = if (isAllDay) ALL_DAY_TIME else form.time.label,
                        date = form.date
                    )
                    onEventSaved()
                }
            }
        },
        errorMessage = when {
            form.showTitleError -> titleError
            showBirthdayTodayError -> birthdayTodayMessage
            form.showPastError -> pastMessage
            else -> null
        },
        modifier = modifier
    ) {
        EntryFormSections(
            state = form,
            categories = EVENT_CATEGORIES,
            minDate = if (isAllDay) today.plusDays(1) else today,
            showTime = !isAllDay
        )
    }
}
