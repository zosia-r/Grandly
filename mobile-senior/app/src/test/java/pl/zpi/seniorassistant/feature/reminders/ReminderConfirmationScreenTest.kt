package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class ReminderConfirmationScreenTest : ScreenTestBase() {

    private val remindersFlow = MutableStateFlow<List<ReminderItem>>(emptyList())
    private val vm = mockk<RemindersViewModel>(relaxed = true) {
        every { reminders } returns remindersFlow
    }

    private val item1 = ReminderItem(
        id = 10L,
        title = "Aspiryna",
        timeStr = "08:00",
        category = ReminderCategory.MEDICATION,
        isDone = false
    )

    private val item2 = ReminderItem(
        id = 20L,
        title = "Cisnienie",
        timeStr = "12:00",
        category = ReminderCategory.MEASUREMENT,
        isDone = true
    )

    private fun show(
        reminderId: Long = 10L,
        onBack: () -> Unit = {},
        onActionDone: () -> Unit = {}
    ) = setScreen {
        ReminderConfirmationScreen(
            reminderId = reminderId,
            onBackClick = onBack,
            onActionDone = onActionDone,
            viewModel = vm
        )
    }

    @Test
    fun reminderFound_displaysDetailsAndMarkAsDoneButton() {
        remindersFlow.value = listOf(item1)
        show(reminderId = 10L)

        rule.onNodeWithText(str(R.string.title_manage_task)).assertIsDisplayed()
        rule.onNodeWithText("08:00").assertIsDisplayed()
        rule.onNodeWithText("Aspiryna").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_mark_as_done)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_delete_task)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_cancel)).assertIsDisplayed()
    }

    @Test
    fun doneReminderFound_displaysDoTaskButton() {
        remindersFlow.value = listOf(item2)
        show(reminderId = 20L)

        rule.onNodeWithText("Cisnienie").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_task_do)).assertIsDisplayed()
    }

    @Test
    fun reminderNotFound_displaysHeaderAndDeleteAndCancelButtons() {
        remindersFlow.value = emptyList()
        show(reminderId = 999L)

        rule.onNodeWithText(str(R.string.title_manage_task)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_delete_task)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_cancel)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_mark_as_done)).assertDoesNotExist()
    }

    @Test
    fun toggleDoneButton_invokesViewModelAndOnActionDone() {
        remindersFlow.value = listOf(item1)
        var actionDone = false
        show(reminderId = 10L, onActionDone = { actionDone = true })

        rule.onNodeWithText(str(R.string.btn_mark_as_done)).performClick()

        assertEquals(true, actionDone)
        verify(exactly = 1) { vm.toggleTaskDone(10L, false) }
    }

    @Test
    fun deleteButton_invokesViewModelAndOnActionDone() {
        remindersFlow.value = listOf(item1)
        var actionDone = false
        show(reminderId = 10L, onActionDone = { actionDone = true })

        rule.onNodeWithText(str(R.string.btn_delete_task)).performClick()

        assertEquals(true, actionDone)
        verify(exactly = 1) { vm.deleteReminder(10L) }
    }

    @Test
    fun cancelButton_invokesOnBackClick() {
        var back = false
        show(onBack = { back = true })

        rule.onNodeWithText(str(R.string.btn_cancel)).performClick()

        assertEquals(true, back)
    }

    @Test
    fun supportsCustomModifier() {
        remindersFlow.value = listOf(item1)
        setScreen {
            ReminderConfirmationScreen(
                reminderId = 10L,
                onBackClick = {},
                onActionDone = {},
                modifier = androidx.compose.ui.Modifier,
                viewModel = vm
            )
        }
        rule.onNodeWithText(str(R.string.title_manage_task)).assertIsDisplayed()
    }
}
