package pl.zpi.seniorassistant.feature.common

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.DialogInterface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowDialog
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.feature.reminders.ReminderCategory
import pl.zpi.seniorassistant.feature.start.ScreenTestBase
import java.time.LocalDate

class AddFormComponentsTest : ScreenTestBase() {

    // ---------------------------------------------------------------- TimeState

    @Test
    fun timeState_defaultsToNoon() {
        assertEquals("12:00", TimeState().label)
    }

    @Test
    fun timeState_padsHoursAndMinutesWithZeros() {
        assertEquals("08:05", TimeState(8, 5).label)
        assertEquals("00:00", TimeState(0, 0).label)
        assertEquals("23:59", TimeState(23, 59).label)
    }

    @Test
    fun timeState_labelFollowsChanges() {
        val time = TimeState(8, 5)

        time.hour = 17
        time.minute = 30

        assertEquals("17:30", time.label)
    }

    // ---------------------------------------------------------------- AddFormScreen

    @Test
    fun addFormScreen_showsTitleBackButtonSaveButtonAndContent() {
        setScreen {
            AddFormScreen(title = "Nowy wpis", onBackClick = {}, onSaveClick = {}) {
                Text("Zawartość formularza")
            }
        }

        rule.onNodeWithText("Nowy wpis").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_back)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.btn_save)).assertIsDisplayed()
        rule.onNodeWithText("Zawartość formularza").assertIsDisplayed()
    }

    @Test
    fun addFormScreen_backButton_callsOnBackClick() {
        var back = 0
        setScreen {
            AddFormScreen(title = "T", onBackClick = { back++ }, onSaveClick = {}) {}
        }

        rule.onNodeWithText(str(R.string.btn_back)).performClick()

        assertEquals(1, back)
    }

    @Test
    fun addFormScreen_saveButton_callsOnSaveClickOnly() {
        var saved = 0
        var back = 0
        setScreen {
            AddFormScreen(title = "T", onBackClick = { back++ }, onSaveClick = { saved++ }) {}
        }

        rule.onNodeWithText(str(R.string.btn_save)).performClick()

        assertEquals(1, saved)
        assertEquals(0, back)
    }

    @Test
    fun addFormScreen_showsEverySectionOfTheContent() {
        setScreen {
            AddFormScreen(title = "T", onBackClick = {}, onSaveClick = {}) {
                FormSection(title = "Pierwsza") { Text("treść 1") }
                FormSection(title = "Druga") { Text("treść 2") }
            }
        }

        rule.onNodeWithText("Pierwsza").assertIsDisplayed()
        rule.onNodeWithText("treść 1").assertIsDisplayed()
        rule.onNodeWithText("Druga").assertIsDisplayed()
        rule.onNodeWithText("treść 2").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- FormSection

    @Test
    fun formSection_showsItsTitleAndContent() {
        setScreen {
            FormSection(title = "Nagłówek") { Text("pod nagłówkiem") }
        }

        rule.onNodeWithText("Nagłówek").assertIsDisplayed()
        rule.onNodeWithText("pod nagłówkiem").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- CategoryPicker

    private val threeCategories =
        listOf(ReminderCategory.MEDICATION, ReminderCategory.MEASUREMENT, ReminderCategory.OTHER)

    @Test
    fun categoryPicker_showsTheNameOfEveryCategory() {
        setScreen {
            CategoryPicker(categories = threeCategories, selected = ReminderCategory.MEDICATION, onSelect = { _, _ -> })
        }

        rule.onNodeWithText(str(R.string.category_medication)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.category_measurement)).assertIsDisplayed()
        rule.onNodeWithText(str(R.string.category_other)).assertIsDisplayed()
    }

    @Test
    fun categoryPicker_tappingACategory_reportsItWithItsName() {
        var picked: Pair<ReminderCategory, String>? = null
        setScreen {
            CategoryPicker(
                categories = threeCategories,
                selected = ReminderCategory.MEDICATION,
                onSelect = { category, name -> picked = category to name }
            )
        }

        rule.onNodeWithText(str(R.string.category_measurement)).performClick()

        assertEquals(ReminderCategory.MEASUREMENT to str(R.string.category_measurement), picked)
    }

    @Test
    fun categoryPicker_nothingTapped_reportsNothing() {
        var picked: Pair<ReminderCategory, String>? = null
        setScreen {
            CategoryPicker(
                categories = threeCategories,
                selected = ReminderCategory.MEDICATION,
                onSelect = { category, name -> picked = category to name }
            )
        }

        assertNull(picked)
    }

    @Test
    fun categoryPicker_moreCategoriesThanColumns_stillShowsAll() {
        val five = listOf(
            ReminderCategory.MEDICATION,
            ReminderCategory.MEASUREMENT,
            ReminderCategory.DOCTOR,
            ReminderCategory.BIRTHDAY,
            ReminderCategory.OTHER
        )
        setScreen {
            CategoryPicker(categories = five, selected = ReminderCategory.MEDICATION, onSelect = { _, _ -> })
        }

        five.forEach { category ->
            rule.onNodeWithText(str(category.displayNameRes)).assertIsDisplayed()
        }
    }

    @Test
    fun categoryPicker_aLastRowWithOneCard_stillWorks() {
        var picked: ReminderCategory? = null
        val four = threeCategories + ReminderCategory.DOCTOR
        setScreen {
            CategoryPicker(categories = four, selected = ReminderCategory.MEDICATION, onSelect = { c, _ -> picked = c })
        }

        rule.onNodeWithText(str(R.string.category_doctor)).performClick()

        assertEquals(ReminderCategory.DOCTOR, picked)
    }

    @Test
    fun categoryPicker_customNumberOfColumns_showsAll() {
        setScreen {
            CategoryPicker(
                categories = threeCategories,
                selected = ReminderCategory.MEDICATION,
                onSelect = { _, _ -> },
                columns = 2
            )
        }

        threeCategories.forEach { category ->
            rule.onNodeWithText(str(category.displayNameRes)).assertIsDisplayed()
        }
    }

    // ---------------------------------------------------------------- TitleField

    @Test
    fun titleField_showsTheValue() {
        setScreen { TitleField(value = "Witamina C", onValueChange = {}) }

        rule.onNodeWithText("Witamina C").assertIsDisplayed()
    }

    @Test
    fun titleField_typing_reportsTheNewText() {
        var text by mutableStateOf("Lek")
        setScreen { TitleField(value = text, onValueChange = { text = it }) }

        rule.onNode(hasSetTextAction()).performTextClearance()
        rule.onNode(hasSetTextAction()).performTextInput("Kardiolog")

        assertEquals("Kardiolog", text)
        rule.onNodeWithText("Kardiolog").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- TimePickerButton

    @Test
    fun timePickerButton_showsTheTime() {
        setScreen { TimePickerButton(time = TimeState(8, 5)) }

        rule.onNodeWithText("08:05").assertIsDisplayed()
    }

    @Test
    fun timePickerButton_tapping_opensTheTimeDialogWithTheCurrentTime() {
        setScreen { TimePickerButton(time = TimeState(8, 5)) }

        rule.onNodeWithText("08:05").performClick()

        val dialog = ShadowDialog.getLatestDialog()
        assertTrue(dialog is TimePickerDialog)
        assertTrue(dialog.isShowing)
    }

    @Test
    fun timePickerButton_confirmingTheDialog_changesTheTime() {
        val time = TimeState(8, 5)
        setScreen { TimePickerButton(time = time) }
        rule.onNodeWithText("08:05").performClick()

        val dialog = ShadowDialog.getLatestDialog() as TimePickerDialog
        dialog.updateTime(17, 30)
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        rule.waitForIdle()

        assertEquals(17, time.hour)
        assertEquals(30, time.minute)
        rule.onNodeWithText("17:30").assertIsDisplayed()
    }

    // ---------------------------------------------------------------- DatePickerButton

    @Test
    fun datePickerButton_showsTheYearOfTheDate() {
        setScreen { DatePickerButton(date = LocalDate.of(2025, 5, 12), onDateSelected = {}) }

        rule.onNodeWithText("2025", substring = true).assertIsDisplayed()
    }

    @Test
    fun datePickerButton_tapping_opensTheDateDialog() {
        setScreen { DatePickerButton(date = LocalDate.of(2025, 5, 12), onDateSelected = {}) }

        rule.onNodeWithText("2025", substring = true).performClick()

        assertNotNull(ShadowDialog.getLatestDialog())
        assertTrue(ShadowDialog.getLatestDialog() is DatePickerDialog)
    }

    @Test
    fun datePickerButton_withAMinimumDate_doesNotAllowEarlierDays() {
        val min = LocalDate.of(2025, 5, 12)
        setScreen {
            DatePickerButton(date = min, onDateSelected = {}, minDate = min)
        }
        rule.onNodeWithText("2025", substring = true).performClick()

        val dialog = ShadowDialog.getLatestDialog() as DatePickerDialog
        val expected = min.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()

        assertEquals(expected, dialog.datePicker.minDate)
    }

    @Test
    fun datePickerButton_withoutAMinimumDate_hasNoLowerLimit() {
        setScreen { DatePickerButton(date = LocalDate.of(2025, 5, 12), onDateSelected = {}) }
        rule.onNodeWithText("2025", substring = true).performClick()

        val dialog = ShadowDialog.getLatestDialog() as DatePickerDialog

        assertTrue(dialog.datePicker.minDate < LocalDate.of(1950, 1, 1)
            .atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli())
    }

    @Test
    fun datePickerButton_confirmingTheDialog_reportsTheChosenDate() {
        var chosen: LocalDate? = null
        setScreen { DatePickerButton(date = LocalDate.of(2025, 5, 12), onDateSelected = { chosen = it }) }
        rule.onNodeWithText("2025", substring = true).performClick()

        val dialog = ShadowDialog.getLatestDialog() as DatePickerDialog
        // The month is counted from zero in the dialog
        dialog.updateDate(2026, 0, 15)
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        rule.waitForIdle()

        assertEquals(LocalDate.of(2026, 1, 15), chosen)
    }
}
