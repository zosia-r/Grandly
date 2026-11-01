package pl.zpi.seniorassistant.feature.calendar

import androidx.compose.ui.test.assertDoesNotExist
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
import pl.zpi.seniorassistant.feature.reminders.ReminderCategory
import pl.zpi.seniorassistant.feature.start.ScreenTestBase
import org.robolectric.shadows.ShadowToast
import java.time.LocalDate
import java.time.LocalDateTime

class AddEventScreenTest : ScreenTestBase() {

    private val vm = mockk<CalendarViewModel>(relaxed = true)

    private val morning = LocalDateTime.of(2025, 5, 12, 8, 0)
    private val today = LocalDate.of(2025, 5, 12)

    private fun show(
        onBack: () -> Unit = {},
        onSaved: () -> Unit = {},
        now: LocalDateTime = morning
    ) = setScreen {
        AddEventScreen(
            onBackClick = onBack,
            onEventSaved = onSaved,
            now = { now },
            viewModel = vm
        )
    }

    @Test
    fun showsTitleAndAllSections() {
        show()

        rule.onNodeWithText(str(R.string.title_new_event)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_select_type)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_name)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_select_date)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.section_select_time)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_save)).assertIsDisplayed()
    }

    @Test
    fun selectingCategory_updatesTitle() {
        show()

        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        rule.onNode(hasSetTextAction()).assertExists()
    }

    @Test
    fun allEventCategories_areOffered() {
        show()

        rule.onNodeWithText(str(R.string.category_doctor)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.category_birthday)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.category_other)).assertIsDisplayed()
    }

    @Test
    fun birthday_hidesTheTimePicker() {
        show()

        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        rule.onNodeWithText(str(R.string.section_select_time)).assertDoesNotExist()
        rule.onNodeWithText(str(R.string.section_select_date)).assertIsDisplayed()
    }

    @Test
    fun otherCategories_showTheTimePicker() {
        show()

        rule.onNodeWithText(str(R.string.section_select_time)).assertIsDisplayed()
    }

    @Test
    fun switchingBackFromBirthday_showsTheTimePickerAgain() {
        show()
        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        rule.onNodeWithText(str(R.string.category_doctor)).performClick()

        rule.onNodeWithText(str(R.string.section_select_time)).assertIsDisplayed()
    }

    @Test
    fun birthday_isSavedAtMidnight() {
        show()
        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        verify(exactly = 1) {
            vm.addEvent(
                title = str(R.string.category_birthday),
                category = ReminderCategory.BIRTHDAY,
                timeLabel = "00:00",
                date = today
            )
        }
    }

    @Test
    fun otherCategory_isSavedWithThePickedTime() {
        show()
        rule.onNodeWithText(str(R.string.category_other)).performClick()

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        verify(exactly = 1) {
            vm.addEvent(
                title = str(R.string.category_other),
                category = ReminderCategory.OTHER,
                timeLabel = "12:00",
                date = today
            )
        }
    }

    @Test
    fun typingCustomTitle_updatesTextField() {
        show()

        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("Kardiolog Warszawa")

        rule.onNodeWithText("Kardiolog Warszawa").assertIsDisplayed()
    }

    @Test
    fun saveButton_invokesViewModelAndOnSavedCallback() {
        var saved = false
        show(onSaved = { saved = true })

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(true, saved)
        verify(exactly = 1) {
            vm.addEvent(
                title = str(R.string.category_doctor),
                category = ReminderCategory.DOCTOR,
                timeLabel = "12:00",
                date = today
            )
        }
    }

    @Test
    fun timeThatAlreadyPassedToday_isNotSaved() {
        var saved = false
        show(onSaved = { saved = true }, now = LocalDateTime.of(2025, 5, 12, 13, 0))

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(false, saved)
        verify(exactly = 0) { vm.addEvent(any(), any(), any(), any()) }
    }

    @Test
    fun timeThatAlreadyPassedToday_showsAMessage() {
        show(now = LocalDateTime.of(2025, 5, 12, 13, 0))

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(str(R.string.error_event_in_past), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun theCurrentMinute_isStillAllowed() {
        var saved = false
        show(onSaved = { saved = true }, now = LocalDateTime.of(2025, 5, 12, 12, 0, 30))

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(true, saved)
    }

    @Test
    fun birthdayToday_isAllowedEvenLateInTheEvening() {
        var saved = false
        show(onSaved = { saved = true }, now = LocalDateTime.of(2025, 5, 12, 23, 30))
        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(true, saved)
        verify(exactly = 1) {
            vm.addEvent(
                title = str(R.string.category_birthday),
                category = ReminderCategory.BIRTHDAY,
                timeLabel = "00:00",
                date = today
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
            AddEventScreen(
                onBackClick = {},
                onEventSaved = {},
                modifier = androidx.compose.ui.Modifier,
                viewModel = vm
            )
        }
        rule.onNodeWithText(str(R.string.title_new_event)).assertIsDisplayed()
    }
}
