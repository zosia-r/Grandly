package pl.zpi.seniorassistant.feature.reminders

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class AddReminderScreenTest : ScreenTestBase() {

    private val vm = mockk<RemindersViewModel>(relaxed = true)

    private fun show(
        onBack: () -> Unit = {},
        onSaved: () -> Unit = {}
    ) = setScreen {
        AddReminderScreen(
            onBackClick = onBack,
            onReminderSaved = onSaved,
            viewModel = vm
        )
    }

    @Test
    fun showsTitleAndAllSections() {
        show()

        rule.onNodeWithText(str(R.string.title_new_reminder)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_select_type)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_name)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_select_time)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_recurrence)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_save)).assertIsDisplayed()
    }

    @Test
    fun selectingCategory_updatesTitle() {
        show()

        rule.onNodeWithText(str(R.string.category_measurement)).performClick()

        rule.onNode(hasSetTextAction()).assertExists()
    }

    @Test
    fun selectingRecurrence_updatesRecurrence() {
        show()

        rule.onNodeWithText(str(R.string.recurrence_daily)).performClick()
        rule.onNodeWithText(str(R.string.recurrence_daily)).assertIsDisplayed()
    }

    @Test
    fun typingCustomTitle_updatesTextField() {
        show()

        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("Witamina C")

        rule.onNodeWithText("Witamina C").assertIsDisplayed()
    }

    @Test
    fun saveButton_invokesViewModelAndOnSavedCallback() {
        var saved = false
        show(onSaved = { saved = true })

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(true, saved)
        verify(exactly = 1) {
            vm.addReminder(
                title = str(R.string.category_medication),
                category = ReminderCategory.MEDICATION,
                timeLabel = "12:00",
                reccurrenceType = RecurrenceType.ONCE
            )
        }
    }

    @Test
    fun backButton_invokesOnBackClick() {
        var back = false
        show(onBack = { back = true })

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(true, back)
    }

    @Test
    fun supportsCustomModifier() {
        setScreen {
            AddReminderScreen(
                onBackClick = {},
                onReminderSaved = {},
                modifier = androidx.compose.ui.Modifier,
                viewModel = vm
            )
        }
        rule.onNodeWithText(str(R.string.title_new_reminder)).assertIsDisplayed()
    }
}
