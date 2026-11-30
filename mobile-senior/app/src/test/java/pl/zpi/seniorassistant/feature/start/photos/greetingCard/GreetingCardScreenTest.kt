package pl.zpi.seniorassistant.feature.start.photos.greetingCard

import androidx.compose.ui.test.and
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Test
import pl.zpi.seniorassistant.R
import pl.zpi.seniorassistant.core.network.GreetingCategory
import pl.zpi.seniorassistant.feature.start.ScreenTestBase

class GreetingCardScreenTest : ScreenTestBase() {

    private var createClicks = 0

    private fun show(state: GreetingCardUiState) {
        setScreen {
            GreetingCardContent(
                state = state,
                onBackClick = {},
                onCategoryCleared = {},
                onCategorySelected = {},
                onCharacterChanged = {},
                onTextChanged = {},
                onNotesChanged = {},
                onCreateClick = { createClicks++ },
                onErrorDismissed = {},
                onFinished = {}
            )
        }
    }

    private fun clickCreate() {
        rule.onNode(hasText(str(R.string.greeting_card_create)) and hasClickAction()).performClick()
    }

    private fun missingMessage(labelRes: Int) =
        str(R.string.greeting_card_missing_field, str(labelRes))

    @Test
    fun form_textFieldsAreLabelledForScreenReaders() {
        show(GreetingCardUiState(category = GreetingCategory.OTHER))

        listOf(
            R.string.greeting_card_character_label,
            R.string.greeting_card_text_label,
            R.string.greeting_card_notes_label_required
        ).forEach { labelRes ->
            rule.onNode(hasSetTextAction() and hasContentDescription(str(labelRes))).assertExists()
        }
    }

    @Test
    fun form_createButtonIsEnabledEvenWhenFieldsAreEmpty() {
        show(GreetingCardUiState(category = GreetingCategory.BIRTHDAY))

        rule.onNode(hasText(str(R.string.greeting_card_create)) and hasClickAction()).assertIsEnabled()
    }

    @Test
    fun form_emptyCharacter_showsWhichFieldIsMissingAndDoesNotCreate() {
        show(GreetingCardUiState(category = GreetingCategory.BIRTHDAY))

        rule.onNodeWithText(missingMessage(R.string.greeting_card_character_label)).assertDoesNotExist()
        clickCreate()

        rule.onNodeWithText(missingMessage(R.string.greeting_card_character_label)).assertIsDisplayed()
        assertEquals(0, createClicks)
    }

    @Test
    fun form_emptyText_pointsAtTheTextField() {
        show(GreetingCardUiState(category = GreetingCategory.BIRTHDAY, character = "kotek"))

        clickCreate()

        rule.onNodeWithText(missingMessage(R.string.greeting_card_text_label)).assertIsDisplayed()
        assertEquals(0, createClicks)
    }

    @Test
    fun form_otherCategoryWithoutNotes_pointsAtTheNotesField() {
        show(GreetingCardUiState(category = GreetingCategory.OTHER, character = "kotek", text = "Sto lat"))

        clickCreate()

        rule.onNodeWithText(missingMessage(R.string.greeting_card_notes_label_required)).assertIsDisplayed()
        assertEquals(0, createClicks)
    }

    @Test
    fun form_optionalNotesMayStayEmpty() {
        show(GreetingCardUiState(category = GreetingCategory.BIRTHDAY, character = "kotek", text = "Sto lat"))

        clickCreate()

        assertEquals(1, createClicks)
        rule.onNodeWithText(missingMessage(R.string.greeting_card_notes_label)).assertDoesNotExist()
    }

    @Test
    fun form_allRequiredFieldsFilled_createsThePicture() {
        show(
            GreetingCardUiState(
                category = GreetingCategory.OTHER,
                character = "kotek",
                text = "Sto lat",
                notes = "na łące"
            )
        )

        clickCreate()

        assertEquals(1, createClicks)
    }

    @Test
    fun failedWithInvalidData_explainsWhichFieldsToChange() {
        show(
            GreetingCardUiState(
                category = GreetingCategory.BIRTHDAY,
                status = GreetingCardStatus.Failed(GreetingCardError.INVALID_DATA)
            )
        )

        rule.onNodeWithText(str(R.string.greeting_card_error_invalid)).assertIsDisplayed()
    }
}
