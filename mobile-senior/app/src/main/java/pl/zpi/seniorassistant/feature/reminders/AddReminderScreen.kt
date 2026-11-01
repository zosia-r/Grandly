package pl.zpi.seniorassistant.feature.reminders

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.common.AddFormScreen
import pl.zpi.seniorassistant.feature.common.CategoryPicker
import pl.zpi.seniorassistant.feature.common.FormSection
import pl.zpi.seniorassistant.feature.common.TimePickerButton
import pl.zpi.seniorassistant.feature.common.TitleField
import pl.zpi.seniorassistant.feature.common.isInThePast
import pl.zpi.seniorassistant.feature.common.rememberTimeState
import pl.zpi.seniorassistant.ui.theme.seniorColors
import java.time.LocalDateTime

// What the senior can create here; doctor visits and birthdays are added from the calendar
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
    val context = LocalContext.current
    val pastMessage = stringResource(R.string.error_reminder_in_past)
    var selectedCategory by remember { mutableStateOf(ReminderCategory.MEDICATION) }
    val defaultCategoryName = stringResource(selectedCategory.displayNameRes)
    var title by remember { mutableStateOf(defaultCategoryName) }

    val time = rememberTimeState()

    var selectedRecurrence by remember { mutableStateOf(RecurrenceType.ONCE) }

    AddFormScreen(
        title = stringResource(R.string.title_new_reminder),
        onBackClick = onBackClick,
        onSaveClick = {
            val current = now()
            if (isInThePast(current.toLocalDate(), time.hour, time.minute, false, current)) {
                Toast.makeText(context, pastMessage, Toast.LENGTH_LONG).show()
            } else {
                viewModel.addReminder(
                    title = title,
                    category = selectedCategory,
                    timeLabel = time.label,
                    reccurrenceType = selectedRecurrence
                )
                onReminderSaved()
            }
        },
        modifier = modifier
    ) {
        FormSection(title = stringResource(R.string.section_select_type)) {
            CategoryPicker(
                categories = REMINDER_CATEGORIES,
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

        FormSection(title = stringResource(R.string.section_select_time)) {
            TimePickerButton(time = time)
        }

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
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RecurrenceType.entries.forEach { recurrence ->
            val isSelected = selected == recurrence
            OutlinedButton(
                onClick = { onSelect(recurrence) },
                modifier = Modifier
                    .weight(1f)
                    .height(56.dp),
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
                    fontSize = 14.sp
                )
            }
        }
    }
}
