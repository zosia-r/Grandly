package pl.zpi.seniorassistant.ui.components

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedButton
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.designsystem.LimitedFontScale
import pl.zpi.seniorassistant.ui.designsystem.ScreenTitle
import pl.zpi.seniorassistant.ui.designsystem.WordSafeText
import pl.zpi.seniorassistant.ui.components.ReminderCategory
import pl.zpi.seniorassistant.ui.theme.seniorColors
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Stable
class TimeState(initialHour: Int = 12, initialMinute: Int = 0) {
    var hour by mutableIntStateOf(initialHour)
    var minute by mutableIntStateOf(initialMinute)

    val label: String
        get() = String.format("%02d:%02d", hour, minute)
}

@Composable
fun rememberTimeState(initialHour: Int = 12, initialMinute: Int = 0): TimeState =
    remember { TimeState(initialHour, initialMinute) }

@Stable
class EntryFormState(
    initialCategory: ReminderCategory,
    initialDate: LocalDate,
    val time: TimeState
) {
    var category by mutableStateOf(initialCategory)
    var date by mutableStateOf(initialDate)
    var title by mutableStateOf("")
    var showTitleError by mutableStateOf(false)
    var showPastError by mutableStateOf(false)

    fun updateTitle(value: String) {
        title = value
        if (value.isNotBlank()) showTitleError = false
    }

    fun clearPastError() {
        showPastError = false
    }

    fun saveIfValid(allDay: Boolean, now: LocalDateTime, onValid: () -> Unit) {
        val titleMissing = title.isBlank()
        val inThePast = isInThePast(date, time.hour, time.minute, allDay, now)
        showTitleError = titleMissing
        showPastError = inThePast
        if (!titleMissing && !inThePast) onValid()
    }
}

@Composable
fun rememberEntryFormState(
    categories: List<ReminderCategory>,
    initialDate: LocalDate
): EntryFormState {
    val time = rememberTimeState()
    val state = remember { EntryFormState(categories.first(), initialDate, time) }
    LaunchedEffect(state.date, state.time.hour, state.time.minute, state.category) {
        state.clearPastError()
    }
    return state
}

@Composable
fun EntryFormSections(
    state: EntryFormState,
    categories: List<ReminderCategory>,
    minDate: LocalDate,
    showTime: Boolean = true,
    dateTitle: String = stringResource(R.string.section_select_date)
) {
    FormSection(title = stringResource(R.string.section_select_type)) {
        CategoryPicker(
            categories = categories,
            selected = state.category,
            onSelect = { category, _ -> state.category = category }
        )
    }

    FormSection(title = stringResource(R.string.section_name)) {
        TitleField(value = state.title, onValueChange = state::updateTitle, isError = state.showTitleError)
    }

    FormSection(title = dateTitle) {
        DatePickerButton(
            date = state.date,
            onDateSelected = { state.date = it },
            minDate = minDate
        )
    }

    if (showTime) {
        FormSection(title = stringResource(R.string.section_select_time)) {
            TimePickerButton(time = state.time)
        }
    }
}

@Composable
fun AddFormScreen(
    title: String,
    onBackClick: () -> Unit,
    onSaveClick: () -> Unit,
    errorMessage: String? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.ime.exclude(WindowInsets.navigationBars))
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        FormHeader(title = title, onBackClick = onBackClick)

        Spacer(modifier = Modifier.height(16.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            content = content
        )

        Spacer(modifier = Modifier.height(16.dp))
        if (errorMessage != null) {
            FormErrorMessage(errorMessage)
            Spacer(modifier = Modifier.height(12.dp))
        }
        SaveButton(onClick = onSaveClick)
    }
}

@Composable
private fun FormHeader(
    title: String,
    onBackClick: () -> Unit
) {
    LimitedFontScale {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ElevatedButton(
                onClick = onBackClick,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.elevatedButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.btn_back),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            ScreenTitle(
                text = title,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun SaveButton(onClick: () -> Unit) {
    ElevatedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp),
        shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.elevatedButtonColors(
            containerColor = MaterialTheme.seniorColors.green.strong,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = stringResource(R.string.btn_save),
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

@Composable
fun FormSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .padding(bottom = 8.dp)
                .semantics { heading() }
        )
        content()
    }
}

@Composable
fun CategoryPicker(
    categories: List<ReminderCategory>,
    selected: ReminderCategory,
    onSelect: (category: ReminderCategory, displayName: String) -> Unit,
    modifier: Modifier = Modifier,
    columns: Int = 3
) {
    val rows = remember(categories, columns) { categories.chunked(columns) }

    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        rows.forEach { rowCategories ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                rowCategories.forEach { category ->
                    CategoryCard(
                        category = category,
                        isSelected = category == selected,
                        onSelect = onSelect,
                        modifier = Modifier.weight(1f)
                    )
                }
                repeat(columns - rowCategories.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: ReminderCategory,
    isSelected: Boolean,
    onSelect: (ReminderCategory, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayName = stringResource(category.displayNameRes)

    ElevatedCard(
        onClick = { onSelect(category, displayName) },
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (isSelected) category.color else MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isSelected) 8.dp else 2.dp),
        modifier = modifier.semantics { selected = isSelected }
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else category.color,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = displayName,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun TitleField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    isError: Boolean = false
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        isError = isError,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            errorBorderColor = MaterialTheme.seniorColors.red.strong
        ),
        textStyle = LocalTextStyle.current.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold)
    )
}

@Composable
fun FormPickerButton(
    icon: ImageVector,
    text: String,
    textSize: TextUnit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.elevatedButtonColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(28.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        WordSafeText(
            text = text,
            maxFontSize = textSize,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}

@Composable
fun TimePickerButton(
    time: TimeState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    FormPickerButton(
        icon = Icons.Default.Schedule,
        text = time.label,
        textSize = 24.sp,
        modifier = modifier,
        onClick = {
            TimePickerDialog(
                context,
                { _, hourOfDay, minute ->
                    time.hour = hourOfDay
                    time.minute = minute
                },
                time.hour,
                time.minute,
                true
            ).show()
        }
    )
}

@Composable
fun DatePickerButton(
    date: LocalDate,
    onDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    minDate: LocalDate? = null
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("d MMMM yyyy", locale) }

    FormPickerButton(
        icon = Icons.Default.CalendarMonth,
        text = date.format(formatter),
        textSize = 20.sp,
        modifier = modifier,
        onClick = {
            val dialog = DatePickerDialog(
                context,
                { _, year, month, dayOfMonth ->
                    onDateSelected(LocalDate.of(year, month + 1, dayOfMonth))
                },
                date.year,
                date.monthValue - 1,
                date.dayOfMonth
            )
            minDate?.let {
                dialog.datePicker.minDate = it.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
            dialog.show()
        }
    )
}

@Composable
fun FormErrorMessage(text: String) {

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.seniorColors.red.soft),
        border = BorderStroke(2.dp, MaterialTheme.seniorColors.red.strong)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.seniorColors.red.strong,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = text,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 24.sp
            )
        }
    }
}
