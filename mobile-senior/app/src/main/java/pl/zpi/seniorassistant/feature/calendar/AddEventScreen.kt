package pl.zpi.seniorassistant.feature.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.common.AddFormScreen
import pl.zpi.seniorassistant.feature.common.CategoryPicker
import pl.zpi.seniorassistant.feature.common.DatePickerButton
import pl.zpi.seniorassistant.feature.common.FormSection
import pl.zpi.seniorassistant.feature.common.TimePickerButton
import pl.zpi.seniorassistant.feature.common.TitleField
import pl.zpi.seniorassistant.feature.common.isInThePast
import pl.zpi.seniorassistant.feature.common.rememberTimeState
import pl.zpi.seniorassistant.feature.reminders.ReminderCategory
import java.time.LocalDateTime

private const val ALL_DAY_TIME = "00:00"

private val EVENT_CATEGORIES = listOf(
    ReminderCategory.DOCTOR,
    ReminderCategory.BIRTHDAY,
    ReminderCategory.OTHER
)

@Composable
fun AddEventScreen(
    onBackClick: () -> Unit,
    onEventSaved: () -> Unit,
    modifier: Modifier = Modifier,
    now: () -> LocalDateTime = { LocalDateTime.now() },
    viewModel: CalendarViewModel = hiltViewModel()
) {
    val pastMessage = stringResource(R.string.error_event_in_past)
    var selectedCategory by remember { mutableStateOf(EVENT_CATEGORIES.first()) }
    val defaultCategoryName = stringResource(selectedCategory.displayNameRes)
    var title by remember { mutableStateOf(defaultCategoryName) }

    val time = rememberTimeState()
    val isAllDay = selectedCategory == ReminderCategory.BIRTHDAY

    var selectedDate by remember { mutableStateOf(now().toLocalDate()) }
    var showPastError by remember { mutableStateOf(false) }

    LaunchedEffect(selectedDate, time.hour, time.minute, isAllDay) {
        showPastError = false
    }


    AddFormScreen(
        title = stringResource(R.string.title_new_event),
        onBackClick = onBackClick,
        onSaveClick = {
            if (isInThePast(selectedDate, time.hour, time.minute, isAllDay, now())) {
                showPastError = true
            } else {
                viewModel.addEvent(
                    title = title,
                    category = selectedCategory,
                    timeLabel = if (isAllDay) ALL_DAY_TIME else time.label,
                    date = selectedDate
                )
                onEventSaved()
            }
        },
        errorMessage = if (showPastError) pastMessage else null,
        modifier = modifier
    ) {
        FormSection(title = stringResource(R.string.section_select_type)) {
            CategoryPicker(
                categories = EVENT_CATEGORIES,
                selected = selectedCategory,
                onSelect = { category, displayName ->
                    selectedCategory = category
                    title = displayName
                }
            )
        }

        FormSection(title = stringResource(R.string.section_name)) {
            TitleField(value = title, onValueChange = { title = it })
        }

        FormSection(title = stringResource(R.string.section_select_date)) {
            DatePickerButton(
                date = selectedDate,
                onDateSelected = { selectedDate = it },
                minDate = now().toLocalDate()
            )
        }

        if (!isAllDay) {
            FormSection(title = stringResource(R.string.section_select_time)) {
                TimePickerButton(time = time)
            }
        }
    }
}
