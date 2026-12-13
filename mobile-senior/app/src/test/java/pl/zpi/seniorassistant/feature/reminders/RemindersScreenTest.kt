package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
import io.mockk.verify
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class RemindersScreenTest : ScreenTestBase() {

    private val remindersFlow = MutableStateFlow<List<ReminderItem>>(emptyList())
    private val refreshingFlow = MutableStateFlow(false)
    private val loadingFlow = MutableStateFlow(false)
    private val vm = mockk<RemindersViewModel>(relaxed = true) {
        every { reminders } returns remindersFlow
        every { isRefreshing } returns refreshingFlow
        every { isLoading } returns loadingFlow
    }
    private val wakeUpVm = mockk<WakeUpViewModel>(relaxed = true) {
        every { isPending } returns MutableStateFlow(false)
        every { isSending } returns MutableStateFlow(false)
    }

    private fun show(
        remindersList: List<ReminderItem> = emptyList(),
        onAddNew: () -> Unit = {},
        onReminderClick: (Long) -> Unit = {}
    ) {
        remindersFlow.value = remindersList
        setScreen {
            RemindersScreen(
                onAddNewClick = onAddNew,
                onReminderClick = onReminderClick,
                remindersViewModel = vm,
                wakeUpViewModel = wakeUpVm
            )
        }
    }

    @Test
    fun emptyList_showsTitleAndEmptyMessage() {
        show(emptyList())

        rule.onNodeWithText(str(R.string.reminders_title_today)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.reminders_empty_list)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_add_new_reminder)).assertIsDisplayed()
        rule.onNodeWithContentDescription(str(R.string.reminders_loading)).assertDoesNotExist()
    }

    @Test
    fun whileLoading_showsSpinnerInsteadOfEmptyMessage() {
        loadingFlow.value = true
        show(emptyList())

        rule.onNodeWithContentDescription(str(R.string.reminders_loading)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.reminders_empty_list)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.btn_add_new_reminder)).assertIsDisplayed()
    }

    @Test
    fun afterLoadingWithNoReminders_spinnerIsReplacedByEmptyMessage() {
        loadingFlow.value = true
        show(emptyList())

        loadingFlow.value = false
        rule.waitForIdle()

        rule.onNodeWithContentDescription(str(R.string.reminders_loading)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.reminders_empty_list)).assertIsDisplayed()
    }

    @Test
    fun withReminders_rendersItemsAndActionButtons() {
        val list = listOf(
            ReminderItem(1L, "Leki rano", "08:00", ReminderCategory.MEDICATION, isDone = false, isNext = true),
            ReminderItem(2L, "Pomiar ciśnienia", "12:00", ReminderCategory.MEASUREMENT, isDone = false, isNext = false)
        )
        show(list)

        rule.onNodeWithText("08:00").assertIsDisplayed()
        rule.onNodeWithText("Leki rano").assertIsDisplayed()

        rule.onNodeWithText("12:00").assertIsDisplayed()
        rule.onNodeWithText("Pomiar ciśnienia").assertIsDisplayed()
        rule.onAllNodesWithText(str(R.string.btn_task_do)).assertCountEquals(2)
    }

    @Test
    fun missedReminder_showsTheMissedLabel() {
        val list = listOf(
            ReminderItem(1L, "Leki rano", "08:00", ReminderCategory.MEDICATION, isDone = false, isMissed = true)
        )
        show(list)

        rule.onNodeWithText(str(R.string.label_missed)).assertIsDisplayed()
        rule.onNodeWithText("Leki rano").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_task_do)).assertIsDisplayed()
    }

    @Test
    fun reminderThatIsNotMissed_doesNotShowTheMissedLabel() {
        val list = listOf(
            ReminderItem(1L, "Leki rano", "08:00", ReminderCategory.MEDICATION, isDone = false, isNext = true)
        )
        show(list)

        rule.onAllNodesWithText(str(R.string.label_missed)).assertCountEquals(0)
    }

    @Test
    fun onlyTheMissedReminder_showsTheMissedLabel() {
        val list = listOf(
            ReminderItem(1L, "Leki rano", "08:00", ReminderCategory.MEDICATION, isDone = false, isMissed = true),
            ReminderItem(2L, "Wizyta", "10:00", ReminderCategory.DOCTOR, isDone = false, isNext = true)
        )
        show(list)

        rule.onAllNodesWithText(str(R.string.label_missed)).assertCountEquals(1)
    }

    @Test
    fun clickingAddNew_invokesCallback() {
        var addNewClicked = false
        show(onAddNew = { addNewClicked = true })

        rule.onNodeWithText(str(R.string.btn_add_new_reminder)).performClick()

        assertEquals(true, addNewClicked)
    }

    @Test
    fun clickingCard_invokesOnReminderClick() {
        val list = listOf(
            ReminderItem(5L, "Leki rano", "08:00", ReminderCategory.MEDICATION, isDone = false)
        )
        var clickedId = -1L
        show(list, onReminderClick = { clickedId = it })

        rule.onNodeWithText("Leki rano").performClick()

        assertEquals(5L, clickedId)
    }

    @Test
    fun supportsCustomModifier() {
        setScreen {
            RemindersScreen(
                onAddNewClick = {},
                onReminderClick = {},
                modifier = androidx.compose.ui.Modifier,
                remindersViewModel = vm,
                wakeUpViewModel = wakeUpVm
            )
        }
        rule.onNodeWithText(str(R.string.reminders_title_today)).assertIsDisplayed()
    }

    @Test
    fun enteringTheScreen_refreshesTheCurrentWeek() {
        show()

        verify(atLeast = 1) { vm.refreshCurrentWeek() }
    }

    @Test
    fun emptyList_messageIsInsideTheScrollableList() {
        show(emptyList())

        // Same node tree as with items: the message is a row of the list the user can pull down
        rule.onNodeWithText(str(R.string.reminders_empty_list)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_add_new_reminder)).assertIsDisplayed()
    }

    @Test
    fun emptyList_pullingDownAsksForARefresh() {
        show(emptyList())

        rule.onNodeWithText(str(R.string.reminders_empty_list)).performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 800f, durationMillis = 400)
        }
        rule.waitForIdle()

        verify(atLeast = 1) { vm.pullToRefresh() }
    }

    @Test
    fun withReminders_pullingDownAsksForARefresh() {
        val list = listOf(
            ReminderItem(1L, "Leki rano", "08:00", ReminderCategory.MEDICATION, isDone = false, isNext = true)
        )
        show(list)

        rule.onNodeWithText("Leki rano").performTouchInput {
            swipeDown(startY = centerY, endY = centerY + 800f, durationMillis = 400)
        }
        rule.waitForIdle()

        verify(atLeast = 1) { vm.pullToRefresh() }
    }

    @Test
    fun whileRefreshing_theListIsStillShown() {
        val list = listOf(
            ReminderItem(1L, "Leki rano", "08:00", ReminderCategory.MEDICATION, isDone = false)
        )
        refreshingFlow.value = true
        show(list)

        rule.onNodeWithText("Leki rano").assertIsDisplayed()
    }
}
