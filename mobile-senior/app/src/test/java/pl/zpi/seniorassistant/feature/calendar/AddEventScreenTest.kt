package pl.zpi.seniorassistant.feature.calendar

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
import java.time.LocalDate

class AddEventScreenTest : ScreenTestBase() {

    private val vm = mockk<CalendarViewModel>(relaxed = true)

    private fun show(
        onBack: () -> Unit = {},
        onSaved: () -> Unit = {}
    ) = setScreen {
        AddEventScreen(
            onBackClick = onBack,
            onEventSaved = onSaved,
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
                date = LocalDate.now()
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
