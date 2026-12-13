package pl.zpi.seniorassistant.feature.reminders

import pl.zpi.seniorassistant.ui.components.ReminderCategory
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
import java.time.LocalDate
import java.time.LocalDateTime

class AddReminderScreenTest : ScreenTestBase() {

    private val vm = mockk<RemindersViewModel>(relaxed = true)

    private val morning = LocalDateTime.of(2025, 5, 12, 8, 0)

    private fun show(
        onBack: () -> Unit = {},
        onSaved: () -> Unit = {},
        now: LocalDateTime = morning
    ) = setScreen {
        AddReminderScreen(
            onBackClick = onBack,
            onReminderSaved = onSaved,
            now = { now },
            viewModel = vm
        )
    }

    private fun typeTitle(title: String = "Kontrola") {
        rule.onNode(hasSetTextAction()).performTextInput(title)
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

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(true, saved)
        verify(exactly = 1) {
            vm.addReminder(
                title = "Kontrola",
                category = ReminderCategory.MEDICATION,
                timeLabel = "12:00",
                recurrence = RecurrenceType.ONCE,
                date = LocalDate.of(2025, 5, 12)
            )
        }
    }

    @Test
    fun timeThatAlreadyPassedToday_isNotSaved() {
        var saved = false
        show(onSaved = { saved = true }, now = LocalDateTime.of(2025, 5, 12, 13, 0))

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(false, saved)
        verify(exactly = 0) { vm.addReminder(any(), any(), any(), any(), any()) }
    }

    @Test
    fun timeThatAlreadyPassedToday_showsAMessage() {
        show(now = LocalDateTime.of(2025, 5, 12, 13, 0))

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        rule.onNodeWithText(str(R.string.error_reminder_in_past)).assertIsDisplayed()
    }

    @Test
    fun theCurrentMinute_isStillAllowed() {
        var saved = false
        show(onSaved = { saved = true }, now = LocalDateTime.of(2025, 5, 12, 12, 0, 30))

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(true, saved)
    }

    @Test
    fun saveWithoutTitle_isNotSaved() {
        var saved = false
        show(onSaved = { saved = true })

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(false, saved)
        verify(exactly = 0) { vm.addReminder(any(), any(), any(), any(), any()) }
    }

    @Test
    fun saveWithoutTitle_showsTheTitleMessage() {
        show()

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        rule.onNodeWithText(str(R.string.error_title_required)).assertIsDisplayed()
    }

    @Test
    fun saveWithoutTitle_inThePast_showsTheTitleMessageFirst() {
        show(now = LocalDateTime.of(2025, 5, 12, 13, 0))

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        rule.onNodeWithText(str(R.string.error_title_required)).assertIsDisplayed()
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
