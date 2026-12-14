package pl.zpi.seniorassistant.feature.reminders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.designsystem.LoadingIndicator
import pl.zpi.seniorassistant.ui.theme.seniorColors
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    onAddNewClick: () -> Unit,
    onReminderClick: (Long) -> Unit,
    topContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    remindersViewModel: RemindersViewModel = hiltViewModel(),
    wakeUpViewModel: WakeUpViewModel = hiltViewModel()
) {
    val reminders by remindersViewModel.reminders.collectAsState()
    val isLoading by remindersViewModel.isLoading.collectAsState()
    val isRefreshing by remindersViewModel.isRefreshing.collectAsState()
    val wakeUpPending by wakeUpViewModel.isPending.collectAsState()
    val wakeUpSending by wakeUpViewModel.isSending.collectAsState()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        remindersViewModel.refreshCurrentWeek()
        wakeUpViewModel.refresh()
    }

    RemindersContent(
        reminders = reminders,
        isLoading = isLoading,
        isRefreshing = isRefreshing,
        wakeUpPending = wakeUpPending,
        wakeUpSending = wakeUpSending,
        onRefresh = remindersViewModel::pullToRefresh,
        onWakeUpClick = wakeUpViewModel::checkIn,
        onAddNewClick = onAddNewClick,
        onReminderClick = onReminderClick,
        topContent = topContent,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersContent(
    reminders: List<ReminderItem>,
    isLoading: Boolean,
    isRefreshing: Boolean,
    wakeUpPending: Boolean,
    wakeUpSending: Boolean,
    onRefresh: () -> Unit,
    onWakeUpClick: () -> Unit,
    onAddNewClick: () -> Unit,
    onReminderClick: (Long) -> Unit,
    topContent: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val showLoading = isLoading && reminders.isEmpty()
    val showEmpty = !isLoading && reminders.isEmpty() && !wakeUpPending

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 16.dp)
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
          Column(modifier = Modifier.fillMaxSize()) {
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.reminders_title_today),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            topContent()

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = if (showEmpty) Arrangement.Center else Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (wakeUpPending) {
                    item(key = "wake_up") {
                        WakeUpCard(
                            isSending = wakeUpSending,
                            onClick = onWakeUpClick
                        )
                    }
                }
                if (showLoading) {
                    item {
                        LoadingIndicator(
                            label = stringResource(R.string.reminders_loading),
                            modifier = Modifier.fillParentMaxSize()
                        )
                    }
                } else if (showEmpty) {
                    item {
                        Text(
                            text =   stringResource(R.string.reminders_empty_list),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    items(reminders, key = { it.id }) { reminder ->
                        ReminderCard(
                            reminder = if (wakeUpPending) reminder.copy(isNext = false) else reminder,
                            onClick = { onReminderClick(reminder.id) }
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }
            }
          }
        }

        ElevatedButton(
            onClick = onAddNewClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.elevatedButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(32.dp))
            Spacer(modifier = Modifier.width(16.dp))
            Text(
                text = stringResource(R.string.btn_add_new_reminder),
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
fun ReminderCard(
    reminder: ReminderItem,
    onClick: () -> Unit
) {
    val cardColor = when {
        reminder.isMissed -> MaterialTheme.seniorColors.red.soft
        reminder.isNext -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surface
    }

    val cardShape = RoundedCornerShape(20.dp)
    val nextLabel = stringResource(R.string.reminder_next)

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.open_reminder),
                role = Role.Button
            ) { onClick() }
            .semantics {
                if (reminder.isNext) stateDescription = nextLabel
            }
            .then(
                when {
                    reminder.isNext -> Modifier.border(4.dp, MaterialTheme.colorScheme.primary, cardShape)
                    reminder.isMissed -> Modifier.border(4.dp, MaterialTheme.seniorColors.red.strong, cardShape)
                    else -> Modifier
                }
            ),
        shape = cardShape,
        colors = CardDefaults.elevatedCardColors(containerColor = cardColor),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (reminder.isNext) 8.dp else 4.dp)
    ) {
        if (LocalDensity.current.fontScale > 1.3f) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ReminderCategoryBadge(reminder)
                    Spacer(modifier = Modifier.width(16.dp))
                    ReminderTexts(reminder, Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.height(12.dp))
                ReminderActionButton(onClick, Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ReminderCategoryBadge(reminder)
                Spacer(modifier = Modifier.width(16.dp))
                ReminderTexts(reminder, Modifier.weight(1f))
                ReminderActionButton(onClick)
            }
        }
    }
}

@Composable
private fun ReminderCategoryBadge(reminder: ReminderItem) {
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(reminder.category.color),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = reminder.category.icon,
            contentDescription = stringResource(reminder.category.displayNameRes),
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(32.dp)
        )
    }
}

@Composable
private fun ReminderTexts(reminder: ReminderItem, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(
            text = if (reminder.allDay) stringResource(R.string.label_all_day) else reminder.timeStr,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = reminder.title,
            fontSize = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (reminder.isMissed) {
            Text(
                text = stringResource(R.string.label_missed),
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.seniorColors.red.strong
            )
        }
    }
}

@Composable
private fun ReminderActionButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.seniorColors.green.strong,
            contentColor = MaterialTheme.colorScheme.onPrimary
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Text(
            text = stringResource(R.string.btn_task_do),
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimary
        )
    }
}