package pl.zpi.seniorassistant.feature.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.zpi.seniorassistant.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.material.icons.filled.Add

data class CalendarEvent(
    val id: Long,
    val title: String,
    val timeStr: String,
    val date: LocalDate
)

@Composable
fun CalendarScreen(
    onAddEventClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CalendarViewModel = hiltViewModel()
) {

    val events by viewModel.events.collectAsState()

    var currentMonday by remember {
        mutableStateOf(LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)))
    }

    val today = remember { LocalDate.now() }

    val weekDays = remember(currentMonday) {
        (0..6).map { currentMonday.plusDays(it.toLong()) }
    }

    val monthYearFormatter = remember {
        DateTimeFormatter.ofPattern("LLLL yyyy", Locale("pl", "PL"))
    }

    LaunchedEffect(currentMonday) {
        viewModel.loadEventsForWeek(currentMonday)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { currentMonday = currentMonday.minusWeeks(1) },
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.calendar_prev_week),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = currentMonday.format(monthYearFormatter).replaceFirstChar { it.uppercase() },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            IconButton(
                onClick = { currentMonday = currentMonday.plusWeeks(1) },
                modifier = Modifier
                    .size(48.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(R.string.calendar_next_week),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        val isCurrentWeek = weekDays.contains(today)
        if (!isCurrentWeek) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedButton(
                onClick = {
                    currentMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
            ) {
                Text(
                    text = stringResource(R.string.calendar_back_to_today).uppercase(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(weekDays, key = { it.toString() }) { date ->
                val dayEvents = events[date] ?: emptyList()
                CalendarDayRow(
                    date = date,
                    isToday = date == today,
                    events = dayEvents
                )
            }
        }
        ElevatedButton(
            onClick = onAddEventClick,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .height(72.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.elevatedButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )

        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Text (
                text = stringResource(R.string.btn_add_new_event),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
fun CalendarDayRow(
    date: LocalDate,
    isToday: Boolean,
    events: List<CalendarEvent>,
    modifier: Modifier = Modifier
) {
    val dayNameFormatter = remember {
        DateTimeFormatter.ofPattern("EEEE", Locale("pl", "PL"))
    }

    val cardShape = RoundedCornerShape(20.dp)
    val cardBg = if (isToday) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
    val borderModifier = if (isToday) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, cardShape) else Modifier

    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .then(borderModifier),
        shape = cardShape,
        colors = CardDefaults.elevatedCardColors(containerColor = cardBg),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isToday) 6.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 90.dp)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.width(110.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = date.dayOfMonth.toString(),
                    fontSize = 36.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = date.format(dayNameFormatter).replaceFirstChar { it.uppercase() },
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(
                modifier = Modifier
                    .width(2.dp)
                    .height(60.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            Spacer(modifier = Modifier.width(16.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                if (events.isNotEmpty()) {
                    events.forEach { event ->
                        CalendarEventItem(event = event)
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }
            }
        }
    }
}

@Composable
fun CalendarEventItem(
    event: CalendarEvent,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = event.timeStr.uppercase(),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = event.title.uppercase(),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}