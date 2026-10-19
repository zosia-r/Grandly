package pl.zpi.seniorassistant.feature.reminders

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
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
    private val vm = mockk<RemindersViewModel>(relaxed = true) {
        every { reminders } returns remindersFlow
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
                viewModel = vm
            )
        }
    }

    @Test
    fun emptyList_showsTitleAndEmptyMessage() {
        show(emptyList())

        rule.onNodeWithText(str(R.string.reminders_title_today)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.reminders_empty_list)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_add_new_reminder)).assertIsDisplayed()
    }

    @Test
    fun withReminders_rendersItemsAndStatusButtons() {
        val list = listOf(
            ReminderItem(1L, "Leki rano", "08:00", ReminderCategory.MEDICATION, isDone = false, isNext = true),
            ReminderItem(2L, "Pomiar ciśnienia", "12:00", ReminderCategory.MEASUREMENT, isDone = true, isNext = false)
        )
        show(list)

        rule.onNodeWithText("08:00").assertIsDisplayed()
        rule.onNodeWithText("Leki rano").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_task_do)).assertIsDisplayed()

        rule.onNodeWithText("12:00").assertIsDisplayed()
        rule.onNodeWithText("Pomiar ciśnienia").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_task_done)).assertIsDisplayed()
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
                viewModel = vm
            )
        }
        rule.onNodeWithText(str(R.string.reminders_title_today)).assertIsDisplayed()
    }
}
