package pl.zpi.seniorassistant.feature.calendar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.mockk.mockk
import io.mockk.verify
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.ui.components.ReminderCategory
import pl.zpi.seniorassistant.feature.start.ScreenTestBase
import java.time.LocalDate
import java.time.LocalDateTime

class AddEventScreenTest : ScreenTestBase() {

    private val vm = mockk<CalendarViewModel>(relaxed = true)

    private val morning = LocalDateTime.of(2025, 5, 12, 8, 0)
    private val today = LocalDate.of(2025, 5, 12)
    private val tomorrow = today.plusDays(1)

    private fun show(
        onBack: () -> Unit = {},
        onSaved: () -> Unit = {},
        now: LocalDateTime = morning,
        initialDate: LocalDate? = null
    ) = setScreen {
        AddEventScreen(
            onBackClick = onBack,
            onEventSaved = onSaved,
            initialDate = initialDate,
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

        listOf(R.string.category_doctor, R.string.category_birthday, R.string.category_event)
            .forEach { id ->
                rule.onNode(hasText(str(id)) and !hasSetTextAction()).assertIsDisplayed()
            }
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
        show(initialDate = tomorrow)
        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        verify(exactly = 1) {
            vm.addEvent(
                title = "Kontrola",
                category = ReminderCategory.BIRTHDAY,
                timeLabel = "00:00",
                date = tomorrow
            )
        }
    }

    @Test
    fun eventCategory_isSavedWithThePickedTime() {
        show()
        rule.onNodeWithText(str(R.string.category_event)).performClick()

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        verify(exactly = 1) {
            vm.addEvent(
                title = "Kontrola",
                category = ReminderCategory.EVENT,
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

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(true, saved)
        verify(exactly = 1) {
            vm.addEvent(
                title = "Kontrola",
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

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        rule.onNodeWithText(str(R.string.error_event_in_past)).assertIsDisplayed()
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
    fun birthdayToday_isNotSaved() {
        var saved = false
        show(onSaved = { saved = true })
        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(false, saved)
        verify(exactly = 0) { vm.addEvent(any(), any(), any(), any()) }
    }

    @Test
    fun birthdayToday_showsAMessage() {
        show()
        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        rule.onNodeWithText(str(R.string.error_birthday_today)).assertIsDisplayed()
    }

    @Test
    fun birthdayToday_withoutTitle_showsTheTitleMessageFirst() {
        show()
        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        rule.onNodeWithText(str(R.string.error_title_required)).assertIsDisplayed()
    }

    @Test
    fun birthdayTomorrow_isAllowedEvenLateInTheEvening() {
        var saved = false
        show(
            onSaved = { saved = true },
            now = LocalDateTime.of(2025, 5, 12, 23, 30),
            initialDate = tomorrow
        )
        rule.onNodeWithText(str(R.string.category_birthday)).performClick()

        typeTitle()
        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(true, saved)
        verify(exactly = 1) {
            vm.addEvent(
                title = "Kontrola",
                category = ReminderCategory.BIRTHDAY,
                timeLabel = "00:00",
                date = tomorrow
            )
        }
    }

    @Test
    fun otherCategoryToday_isStillAllowed() {
        var saved = false
        show(onSaved = { saved = true })
        rule.onNodeWithText(str(R.string.category_event)).performClick()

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
        verify(exactly = 0) { vm.addEvent(any(), any(), any(), any()) }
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
